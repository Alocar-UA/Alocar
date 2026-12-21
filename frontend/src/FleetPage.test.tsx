import { StrictMode } from 'react';
import { act, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { FleetPage } from './FleetPage';
import type { DayOfWeek, FleetHub, ScooterTransfer, SubfleetDetail } from './api';

const EVERY_DAY: DayOfWeek[] = [
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
  'SUNDAY',
];

function hub(
  id: number,
  name: string,
  subfleetId: number,
  subfleetName: string,
  capacity: number,
): FleetHub {
  return {
    id,
    name,
    block: 'Entrada',
    capacity,
    subfleetId,
    subfleetName,
    openingTime: null,
    closingTime: null,
    openDays: EVERY_DAY,
    scooters: [],
    latitude: null,
    longitude: null,
  };
}

function subfleet(id: number, franchiseId: number, name: string): SubfleetDetail {
  return { id, franchiseId, name, joinLinkActive: true, joinToken: `tok-${id}` };
}

interface Call {
  method: string;
  url: string;
  body?: unknown;
}

/**
 * A small in-memory backend: Vale da Ria (id 1) has Ria Nova (10) and Jardim do Rio (11); Porto
 * Sereno (2) has Farol Azul (20). Tests can make one request fail with `failNext`. Every join link
 * starts active, with the token `tok-<subfleet id>`.
 */
function fakeBackend() {
  const subfleets: SubfleetDetail[] = [
    subfleet(11, 1, 'Condomínio Jardim do Rio'),
    subfleet(10, 1, 'Residência Ria Nova'),
    subfleet(20, 2, 'Residência Farol Azul'),
  ];
  const hubs: FleetHub[] = [
    hub(100, 'Hub Ria Nova', 10, 'Residência Ria Nova', 2),
    hub(101, 'Hub Jardim', 11, 'Condomínio Jardim do Rio', 4),
    hub(200, 'Hub Farol', 20, 'Residência Farol Azul', 4),
  ];
  hubs[0].scooters = [
    { id: 7, code: 'TR-007', hubId: 100, status: 'AVAILABLE' },
    { id: 8, code: 'TR-008', hubId: 100, status: 'MAINTENANCE' },
  ];
  const transfers: ScooterTransfer[] = [];
  const calls: Call[] = [];
  let nextCode = 9;
  let failNext: { status: number; detail: string } | null = null;

  const json = (status: number, body: unknown) =>
    Promise.resolve({ ok: status < 400, status, json: () => Promise.resolve(body) });

  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET';
    const body = init?.body ? JSON.parse(init.body as string) : undefined;
    calls.push({ method, url, body });
    if (method !== 'GET' && failNext) {
      const failure = failNext;
      failNext = null;
      return json(failure.status, { status: failure.status, detail: failure.detail });
    }
    let match: RegExpMatchArray | null;
    if (url === '/api/v1/franchises') {
      return json(200, [
        { id: 2, city: 'Porto Sereno' },
        { id: 1, city: 'Vale da Ria' },
      ]);
    }
    if ((match = url.match(/^\/api\/v1\/franchises\/(\d+)\/subfleets$/))) {
      const franchiseId = Number(match[1]);
      if (method === 'POST') {
        const created = subfleet(30 + subfleets.length, franchiseId, body.name);
        subfleets.push(created);
        return json(201, created);
      }
      // As the API: a list never carries the token of the join links.
      return json(
        200,
        subfleets
          .filter((s) => s.franchiseId === franchiseId)
          .map((s) => ({ ...s, joinToken: undefined })),
      );
    }
    if ((match = url.match(/^\/api\/v1\/subfleets\/(\d+)$/))) {
      return json(
        200,
        subfleets.find((s) => s.id === Number(match![1])),
      );
    }
    if ((match = url.match(/^\/api\/v1\/subfleets\/(\d+)\/join-link$/))) {
      const target = subfleets.find((s) => s.id === Number(match![1]))!;
      target.joinLinkActive = method === 'POST';
      target.joinToken = method === 'POST' ? `novo-${target.id}` : undefined;
      return method === 'POST'
        ? json(200, { token: target.joinToken, active: true })
        : json(204, undefined);
    }
    if ((match = url.match(/^\/api\/v1\/franchises\/(\d+)\/hubs$/))) {
      const inFranchise = Number(match[1]) === 1 ? [10, 11] : [20];
      return json(
        200,
        hubs.filter((h) => inFranchise.includes(h.subfleetId)),
      );
    }
    if ((match = url.match(/^\/api\/v1\/subfleets\/(\d+)\/hubs$/)) && method === 'POST') {
      const subfleetId = Number(match[1]);
      const created = hub(
        300 + hubs.length,
        body.name,
        subfleetId,
        `Subfrota ${subfleetId}`,
        body.capacity,
      );
      created.block = body.block;
      created.latitude = body.latitude ?? null;
      created.longitude = body.longitude ?? null;
      hubs.push(created);
      return json(201, created);
    }
    if ((match = url.match(/^\/api\/v1\/hubs\/(\d+)\/scooters$/)) && method === 'POST') {
      const target = hubs.find((h) => h.id === Number(match![1]))!;
      const scooter = {
        id: nextCode,
        code: `TR-00${nextCode}`,
        hubId: target.id,
        status: 'AVAILABLE' as const,
      };
      nextCode++;
      target.scooters.push(scooter);
      return json(201, scooter);
    }
    if ((match = url.match(/^\/api\/v1\/scooters\/(\d+)\/transfers$/))) {
      const scooterId = Number(match[1]);
      if (method === 'GET') {
        return json(
          200,
          transfers.filter((t) => t.scooterId === scooterId),
        );
      }
      const from = hubs.find((h) => h.scooters.some((s) => s.id === scooterId))!;
      const to = hubs.find((h) => h.id === body.hubId)!;
      const scooter = from.scooters.find((s) => s.id === scooterId)!;
      from.scooters = from.scooters.filter((s) => s.id !== scooterId);
      to.scooters.push({ ...scooter, hubId: to.id });
      const transfer: ScooterTransfer = {
        id: transfers.length + 1,
        scooterId,
        scooterCode: scooter.code,
        fromHubId: from.id,
        fromHubName: from.name,
        toHubId: to.id,
        toHubName: to.name,
        transferredAt: '2026-11-30T10:00:00Z',
      };
      transfers.unshift(transfer);
      return json(201, transfer);
    }
    return json(404, { status: 404, detail: `Sem rota para ${method} ${url}` });
  });

  return {
    fetchMock,
    calls,
    hubs,
    subfleets,
    failNextWith(status: number, detail: string) {
      failNext = { status, detail };
    },
  };
}

let backend: ReturnType<typeof fakeBackend>;

/** The API lists subfleets by name, so the page opens on the first of them. */
async function renderPage() {
  render(<FleetPage franchiseId={1} />);
  await screen.findByRole('region', { name: 'Hub Jardim' });
  await userEvent.selectOptions(subfleetSelect(), 'Residência Ria Nova');
  await screen.findByRole('region', { name: 'Hub Ria Nova' });
}

function subfleetSelect() {
  return screen.getByLabelText('Subfrota');
}

function lastPost() {
  const posts = backend.calls.filter((c) => c.method === 'POST');
  return posts[posts.length - 1];
}

describe('FleetPage (US11)', () => {
  beforeEach(() => {
    backend = fakeBackend();
    vi.stubGlobal('fetch', backend.fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the hubs of the chosen subfleet with their places and scooters', async () => {
    await renderPage();

    expect(subfleetSelect()).toHaveDisplayValue('Residência Ria Nova');
    const riaNova = screen.getByRole('region', { name: 'Hub Ria Nova' });
    expect(riaNova).toHaveTextContent('2 de 2 lugares ocupados');
    expect(within(riaNova).getByText('TR-007 (disponível)')).toBeInTheDocument();
    expect(within(riaNova).getByText('TR-008 (em manutenção)')).toBeInTheDocument();
    expect(screen.queryByRole('region', { name: 'Hub Jardim' })).not.toBeInTheDocument();
  });

  it('names the states of a scooter that may have been stolen or was retired (US12)', async () => {
    backend.hubs[1].scooters = [
      { id: 30, code: 'TR-030', hubId: 101, status: 'POSSIBLE_THEFT' },
      { id: 31, code: 'TR-031', hubId: 101, status: 'RETIRED' },
    ];
    render(<FleetPage franchiseId={1} />);

    const jardim = await screen.findByRole('region', { name: 'Hub Jardim' });
    expect(within(jardim).getByText('TR-030 (possível roubo)')).toBeInTheDocument();
    expect(within(jardim).getByText('TR-031 (retirada)')).toBeInTheDocument();
  });

  it('switching subfleet shows its hubs', async () => {
    await renderPage();

    await userEvent.selectOptions(subfleetSelect(), 'Condomínio Jardim do Rio');
    expect(await screen.findByRole('region', { name: 'Hub Jardim' })).toHaveTextContent(
      '0 de 4 lugares ocupados',
    );
  });

  it('registers a hub in the subfleet', async () => {
    await renderPage();

    await userEvent.type(screen.getByLabelText('Nome do hub'), 'Hub Central');
    await userEvent.type(screen.getByLabelText('Bloco'), 'C');
    await userEvent.clear(screen.getByLabelText('Capacidade'));
    await userEvent.type(screen.getByLabelText('Capacidade'), '6');
    await userEvent.click(screen.getByRole('button', { name: 'Registar hub' }));

    expect(await screen.findByRole('status')).toHaveTextContent('Hub registado: Hub Central');
    expect(lastPost()).toEqual({
      method: 'POST',
      url: '/api/v1/subfleets/10/hubs',
      body: { name: 'Hub Central', block: 'C', capacity: 6 },
    });
  });

  it('registers a hub at its place on the map (US12)', async () => {
    await renderPage();

    await userEvent.type(screen.getByLabelText('Nome do hub'), 'Hub Central');
    await userEvent.type(screen.getByLabelText('Bloco'), 'C');
    await userEvent.type(screen.getByLabelText('Latitude'), '40.6310');
    await userEvent.type(screen.getByLabelText('Longitude'), '-8.6590');
    await userEvent.click(screen.getByRole('button', { name: 'Registar hub' }));

    expect(await screen.findByRole('status')).toHaveTextContent('Hub registado: Hub Central');
    expect(lastPost().body).toEqual({
      name: 'Hub Central',
      block: 'C',
      capacity: 4,
      latitude: 40.631,
      longitude: -8.659,
    });
  });

  it('says which hubs are on the map and which are not (US12)', async () => {
    backend.hubs[0].latitude = 40.631;
    backend.hubs[0].longitude = -8.659;
    await renderPage();

    expect(screen.getByRole('region', { name: 'Hub Ria Nova' })).toHaveTextContent(
      'No mapa em 40.631, -8.659',
    );
    await userEvent.selectOptions(subfleetSelect(), 'Condomínio Jardim do Rio');
    expect(await screen.findByRole('region', { name: 'Hub Jardim' })).toHaveTextContent(
      'Fora do mapa: sem alertas de roubo',
    );
  });

  it('shows why a hub was refused', async () => {
    await renderPage();
    backend.failNextWith(409, 'A franquia já tem um hub com este nome');

    await userEvent.type(screen.getByLabelText('Nome do hub'), 'Hub Jardim');
    await userEvent.type(screen.getByLabelText('Bloco'), 'J');
    await userEvent.click(screen.getByRole('button', { name: 'Registar hub' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'A franquia já tem um hub com este nome',
    );
  });

  it('adds a scooter to a hub and shows its generated code', async () => {
    await renderPage();
    await userEvent.selectOptions(subfleetSelect(), 'Condomínio Jardim do Rio');
    const jardim = await screen.findByRole('region', { name: 'Hub Jardim' });

    await userEvent.click(within(jardim).getByRole('button', { name: 'Adicionar trotinete' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Trotinete TR-009 adicionada ao Hub Jardim',
    );
    expect(await within(jardim).findByText('TR-009 (disponível)')).toBeInTheDocument();
    expect(lastPost()?.url).toBe('/api/v1/hubs/101/scooters');
  });

  it('shows the refusal when the hub is full', async () => {
    await renderPage();
    backend.failNextWith(409, 'O hub está cheio');

    await userEvent.click(
      within(screen.getByRole('region', { name: 'Hub Ria Nova' })).getByRole('button', {
        name: 'Adicionar trotinete',
      }),
    );

    expect(await screen.findByRole('alert')).toHaveTextContent('O hub está cheio');
  });

  it('transfers a scooter to a hub of another subfleet of the city and shows the history', async () => {
    await renderPage();

    await userEvent.selectOptions(screen.getByLabelText('Trotinete'), 'TR-007');
    const destination = screen.getByLabelText('Hub de destino');
    const options = within(destination)
      .getAllByRole('option')
      .map((o) => o.textContent);
    expect(options).toContain('Hub Jardim (Condomínio Jardim do Rio)');
    expect(options).not.toContain('Hub Ria Nova (Residência Ria Nova)');
    expect(options).not.toContain('Hub Farol (Residência Farol Azul)');
    expect(screen.getByText('Ainda não foi transferida.')).toBeInTheDocument();

    await userEvent.selectOptions(destination, 'Hub Jardim (Condomínio Jardim do Rio)');
    await userEvent.click(screen.getByRole('button', { name: 'Transferir' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'TR-007 transferida para Hub Jardim',
    );
    expect(lastPost()).toEqual({
      method: 'POST',
      url: '/api/v1/scooters/7/transfers',
      body: { hubId: 101 },
    });
    const history = await screen.findByRole('list', { name: 'Histórico de transferências' });
    expect(history).toHaveTextContent('Hub Ria Nova → Hub Jardim');
    expect(screen.getByRole('region', { name: 'Hub Ria Nova' })).toHaveTextContent(
      '1 de 2 lugares ocupados',
    );
  });

  it('shows why a transfer was refused', async () => {
    await renderPage();
    backend.failNextWith(409, 'Só se transferem trotinetes disponíveis');

    await userEvent.selectOptions(screen.getByLabelText('Trotinete'), 'TR-008');
    await userEvent.selectOptions(
      screen.getByLabelText('Hub de destino'),
      'Hub Jardim (Condomínio Jardim do Rio)',
    );
    await userEvent.click(screen.getByRole('button', { name: 'Transferir' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Só se transferem trotinetes disponíveis',
    );
  });

  it('does not list franchises', async () => {
    await renderPage();

    expect(backend.calls.some((c) => c.url === '/api/v1/franchises')).toBe(false);
    expect(screen.queryByRole('combobox', { name: 'Franquia' })).not.toBeInTheDocument();
  });

  it('shows an error when the fleet cannot be loaded', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: false, status: 500 }));

    render(<FleetPage franchiseId={1} />);

    expect(await screen.findByRole('alert')).toHaveTextContent('HTTP 500');
  });

  it('a late answer to an earlier load does not reset the chosen subfleet', async () => {
    // Strict Mode runs the effect twice in development: the first request may answer last.
    let answerFirstLoad: () => void = () => {};
    let deferred = false;
    vi.stubGlobal('fetch', (url: string, init?: RequestInit) => {
      const answer = backend.fetchMock(url, init);
      if (!deferred && url === '/api/v1/franchises/1/subfleets') {
        deferred = true;
        return new Promise((resolve) => (answerFirstLoad = () => resolve(answer)));
      }
      return answer;
    });
    render(
      <StrictMode>
        <FleetPage franchiseId={1} />
      </StrictMode>,
    );

    await screen.findByRole('region', { name: 'Hub Jardim' });
    await userEvent.selectOptions(subfleetSelect(), 'Residência Ria Nova');
    await act(async () => answerFirstLoad());

    expect(subfleetSelect()).toHaveValue('10');
  });

  it('a late hubs answer to an earlier load does not overwrite a hub registered meanwhile', async () => {
    // Strict Mode runs the effect twice in development: the first hubs request may answer last.
    let answerFirstLoad: () => void = () => {};
    let deferred = false;
    vi.stubGlobal('fetch', (url: string, init?: RequestInit) => {
      const answer = backend.fetchMock(url, init);
      if (!deferred && url === '/api/v1/franchises/1/hubs') {
        deferred = true;
        return new Promise((resolve) => (answerFirstLoad = () => resolve(answer)));
      }
      return answer;
    });
    render(
      <StrictMode>
        <FleetPage franchiseId={1} />
      </StrictMode>,
    );

    await screen.findByRole('region', { name: 'Hub Jardim' });
    await userEvent.type(screen.getByLabelText('Nome do hub'), 'Hub Central');
    await userEvent.type(screen.getByLabelText('Bloco'), 'C');
    await userEvent.click(screen.getByRole('button', { name: 'Registar hub' }));
    await screen.findByRole('region', { name: 'Hub Central' });
    await act(async () => answerFirstLoad());

    expect(screen.getByRole('region', { name: 'Hub Central' })).toBeInTheDocument();
  });
});

const joinLink = (token: string) => `${window.location.origin}/aderir?token=${token}`;

function joinPanel() {
  return screen.getByRole('region', { name: 'Adesão dos residentes' });
}

async function createSubfleetNamed(name: string) {
  await userEvent.type(screen.getByLabelText('Nome da subfrota'), name);
  await userEvent.click(screen.getByRole('button', { name: 'Criar subfrota' }));
}

describe('FleetPage: subfleets and their join links (US10)', () => {
  beforeEach(() => {
    backend = fakeBackend();
    vi.stubGlobal('fetch', backend.fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('a franchise without subfleets is asked to create the first one, and nothing else', async () => {
    backend.subfleets.length = 0;
    backend.hubs.length = 0;
    render(<FleetPage franchiseId={1} />);

    expect(
      await screen.findByText(
        'Esta franquia ainda não tem subfrotas. Crie a primeira para registar hubs e trotinetes e convidar o gestor.',
      ),
    ).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Criar subfrota' })).toBeInTheDocument();
    expect(screen.queryByLabelText('Subfrota')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Registar hub' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Transferir' })).not.toBeInTheDocument();
  });

  it('creates the first subfleet, chooses it and shows its join link to send', async () => {
    backend.subfleets.length = 0;
    backend.hubs.length = 0;
    render(<FleetPage franchiseId={1} />);
    await screen.findByRole('button', { name: 'Criar subfrota' });

    await createSubfleetNamed('Residência Nova Maré');

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Subfrota criada: Residência Nova Maré',
    );
    expect(lastPost()).toEqual({
      method: 'POST',
      url: '/api/v1/franchises/1/subfleets',
      body: { name: 'Residência Nova Maré' },
    });
    expect(subfleetSelect()).toHaveDisplayValue('Residência Nova Maré');
    expect(await screen.findByLabelText('Link de adesão')).toHaveValue(joinLink('tok-30'));
    expect(screen.getByRole('button', { name: 'Registar hub' })).toBeInTheDocument();
    expect(screen.getByLabelText('Nome da subfrota')).toHaveValue('');
  });

  it('a new subfleet joins the others in order of name', async () => {
    await renderPage();

    await createSubfleetNamed('Residência Nova Maré');

    await screen.findByRole('status');
    expect(
      within(subfleetSelect())
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual(['Condomínio Jardim do Rio', 'Residência Nova Maré', 'Residência Ria Nova']);
    expect(subfleetSelect()).toHaveDisplayValue('Residência Nova Maré');
  });

  it('shows why a subfleet was refused and keeps the name to correct it', async () => {
    await renderPage();
    backend.failNextWith(409, 'A franquia já tem uma subfrota com este nome');

    await createSubfleetNamed('Residência Ria Nova');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível criar a subfrota: A franquia já tem uma subfrota com este nome',
    );
    expect(screen.getByLabelText('Nome da subfrota')).toHaveValue('Residência Ria Nova');
  });

  it('shows the join link of the chosen subfleet', async () => {
    await renderPage();
    expect(await screen.findByLabelText('Link de adesão')).toHaveValue(joinLink('tok-10'));

    await userEvent.selectOptions(subfleetSelect(), 'Condomínio Jardim do Rio');

    await vi.waitFor(() =>
      expect(screen.getByLabelText('Link de adesão')).toHaveValue(joinLink('tok-11')),
    );
  });

  it('replaces the join link with a new one', async () => {
    await renderPage();
    await screen.findByLabelText('Link de adesão');

    await userEvent.click(within(joinPanel()).getByRole('button', { name: 'Gerar link novo' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Link de adesão novo gerado para Residência Ria Nova. O anterior deixou de funcionar.',
    );
    expect(lastPost().url).toBe('/api/v1/subfleets/10/join-link');
    expect(screen.getByLabelText('Link de adesão')).toHaveValue(joinLink('novo-10'));
  });

  it('disables the join link, and a new one opens the residence again', async () => {
    await renderPage();
    await screen.findByLabelText('Link de adesão');

    await userEvent.click(within(joinPanel()).getByRole('button', { name: 'Desativar link' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Link de adesão de Residência Ria Nova desativado. Quem já aderiu mantém a conta.',
    );
    expect(backend.calls[backend.calls.length - 1]).toMatchObject({
      method: 'DELETE',
      url: '/api/v1/subfleets/10/join-link',
    });
    expect(screen.queryByLabelText('Link de adesão')).not.toBeInTheDocument();
    expect(joinPanel()).toHaveTextContent('O link de adesão está desativado');
    expect(screen.queryByRole('button', { name: 'Desativar link' })).not.toBeInTheDocument();

    await userEvent.click(within(joinPanel()).getByRole('button', { name: 'Gerar link novo' }));

    expect(await screen.findByLabelText('Link de adesão')).toHaveValue(joinLink('novo-10'));
  });

  it.each([
    ['Gerar link novo', 'Não foi possível gerar o link de adesão: HTTP 500'],
    ['Desativar link', 'Não foi possível desativar o link de adesão: HTTP 500'],
  ])('%s: shows the error and keeps the link in force', async (button, message) => {
    await renderPage();
    await screen.findByLabelText('Link de adesão');
    backend.failNextWith(500, '');

    await userEvent.click(within(joinPanel()).getByRole('button', { name: button }));

    expect(await screen.findByRole('alert')).toHaveTextContent(message);
    expect(screen.getByLabelText('Link de adesão')).toHaveValue(joinLink('tok-10'));
  });

  it('says why the join link could not be loaded and still shows the fleet', async () => {
    vi.stubGlobal('fetch', (url: string, init?: RequestInit) =>
      url === '/api/v1/subfleets/11'
        ? Promise.resolve({ ok: false, status: 500, json: () => Promise.reject(new Error()) })
        : backend.fetchMock(url, init),
    );
    render(<FleetPage franchiseId={1} />);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar o link de adesão: HTTP 500',
    );
    expect(screen.getByRole('region', { name: 'Hub Jardim' })).toBeInTheDocument();
  });
});
