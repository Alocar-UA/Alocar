import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { CurrentUsePage } from './CurrentUsePage';
import type { Hub, Use } from './api';
import { saveSession } from './session';

const HUBS: Hub[] = [
  {
    id: 1,
    name: 'Hub Bloco A',
    block: 'A',
    capacity: 8,
    openingTime: null,
    closingTime: null,
    openDays: ['MONDAY'],
    availableScooters: 1,
  },
  {
    id: 2,
    name: 'Hub Bloco B',
    block: 'B',
    capacity: 4,
    openingTime: null,
    closingTime: null,
    openDays: ['MONDAY'],
    availableScooters: 0,
  },
];

const ACTIVE: Use = {
  id: 11,
  residentId: 3,
  scooterId: 1,
  scooterCode: 'TR-001',
  hubId: 1,
  startedAt: '2026-12-08T13:30:00Z',
  durationMinutes: 60,
  expectedEndAt: '2026-12-08T14:30:00Z',
  amountPaidCents: 300,
  endedAt: null,
  lateMinutes: null,
  fineCents: null,
  active: true,
  hubClosesBeforeExpectedEnd: false,
  returnWarning: null,
  awaitingLock: false,
  lost: false,
};

const PREVIOUS: Use = {
  ...ACTIVE,
  id: 7,
  scooterId: 2,
  scooterCode: 'TR-002',
  hubId: 2,
  startedAt: '2026-12-07T09:00:00Z',
  expectedEndAt: '2026-12-07T09:30:00Z',
  endedAt: '2026-12-07T09:20:00Z',
  lateMinutes: 0,
  fineCents: 0,
  active: false,
};

function returned(lateMinutes: number, fineCents: number | null): Use {
  return {
    ...ACTIVE,
    endedAt: '2026-12-08T14:45:00Z',
    lateMinutes,
    fineCents,
    active: false,
  };
}

function reply(status: number, body?: unknown) {
  return Promise.resolve({
    ok: status >= 200 && status < 300,
    status,
    json: () => (body === undefined ? Promise.reject(new Error('no body')) : Promise.resolve(body)),
  });
}

/** Answers like the server: the resident's uses, the hubs and the return. */
function server(overrides: Record<string, () => ReturnType<typeof reply>> = {}) {
  return vi.fn((url: string, init?: RequestInit) => {
    const key = `${init?.method ?? 'GET'} ${url}`;
    if (overrides[key]) {
      return overrides[key]();
    }
    switch (key) {
      case 'GET /api/v1/residents/3/uses':
        return reply(200, [ACTIVE, PREVIOUS]);
      case 'GET /api/v1/hubs':
        return reply(200, HUBS);
      case 'POST /api/v1/uses/11/return':
        return reply(200, returned(0, 0));
      default:
        return reply(404, { detail: `unexpected ${key}` });
    }
  });
}

let fetchMock: ReturnType<typeof server>;

function useServer(overrides?: Record<string, () => ReturnType<typeof reply>>) {
  fetchMock = server(overrides);
  vi.stubGlobal('fetch', fetchMock);
}

function renderPage() {
  render(
    <MemoryRouter>
      <CurrentUsePage residentId={3} />
    </MemoryRouter>,
  );
}

async function giveBack() {
  await userEvent.click(await screen.findByRole('button', { name: 'Devolver no Hub Bloco A' }));
}

describe('CurrentUsePage', () => {
  beforeEach(() => {
    sessionStorage.clear();
    saveSession({
      token: 'token-123',
      expiresAt: new Date(Date.now() + 3600_000).toISOString(),
      me: {
        accountId: 1,
        email: 'residente@exemplo.pt',
        role: 'RESIDENT',
        residentId: 3,
        subfleetId: null,
        franchiseId: null,
        scopeName: 'Residente',
      },
    });
    useServer();
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
    sessionStorage.clear();
  });

  // --- US05: the warnings about the end of the chosen time ---

  function useActiveUse(use: Partial<Use>) {
    useServer({ 'GET /api/v1/residents/3/uses': () => reply(200, [{ ...ACTIVE, ...use }]) });
  }

  it('warns when the chosen time ends soon (US05)', async () => {
    useActiveUse({ returnWarning: 'ENDS_SOON' });
    renderPage();

    const warnings = await screen.findByRole('region', { name: 'Avisos' });
    expect(warnings).toHaveTextContent(
      'O tempo escolhido está a acabar: devolva a trotinete no Hub Bloco A até às 14:30.',
    );
  });

  it('warns that the time is over and the fine starts at 10 min late (US05, BR8)', async () => {
    useActiveUse({ returnWarning: 'LATE' });
    renderPage();

    const warnings = await screen.findByRole('region', { name: 'Avisos' });
    expect(warnings).toHaveTextContent(
      'O tempo acabou às 14:30. Devolva a trotinete no Hub Bloco A: com 10 min de atraso ou mais paga coima.',
    );
  });

  it('shows no warning while there is time left', async () => {
    renderPage();

    await screen.findByRole('button', { name: 'Devolver no Hub Bloco A' });
    expect(screen.queryByRole('region', { name: 'Avisos' })).not.toBeInTheDocument();
  });

  it('warns when the hub now closes before the expected end (US09)', async () => {
    useActiveUse({ hubClosesBeforeExpectedEnd: true });
    renderPage();

    const warnings = await screen.findByRole('region', { name: 'Avisos' });
    expect(warnings).toHaveTextContent(
      'O horário do Hub Bloco A mudou e o hub fecha antes do fim previsto: devolva a trotinete antes de fechar.',
    );
  });

  it('when the hub closes before the end, does not tell to return by the end (US05, US09)', async () => {
    useActiveUse({ returnWarning: 'ENDS_SOON', hubClosesBeforeExpectedEnd: true });
    renderPage();

    const warnings = await screen.findByRole('region', { name: 'Avisos' });
    expect(warnings).toHaveTextContent(
      'O tempo escolhido está a acabar: devolva a trotinete no Hub Bloco A.',
    );
    expect(warnings).toHaveTextContent('devolva a trotinete antes de fechar.');
    expect(warnings).not.toHaveTextContent('até às 14:30');
  });

  it('once late, does not tell to return before the hub closes (US05, US09)', async () => {
    useActiveUse({ returnWarning: 'LATE', hubClosesBeforeExpectedEnd: true });
    renderPage();

    const warnings = await screen.findByRole('region', { name: 'Avisos' });
    expect(warnings).toHaveTextContent('O tempo acabou às 14:30.');
    expect(warnings).not.toHaveTextContent('antes de fechar');
  });

  it('updates the warning without reloading the page (US05)', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    let warning: Use['returnWarning'] = null;
    useServer({
      'GET /api/v1/residents/3/uses': () => reply(200, [{ ...ACTIVE, returnWarning: warning }]),
    });
    renderPage();
    await screen.findByRole('button', { name: 'Devolver no Hub Bloco A' });
    expect(screen.queryByRole('region', { name: 'Avisos' })).not.toBeInTheDocument();

    warning = 'ENDS_SOON';
    await vi.advanceTimersByTimeAsync(30_000);
    expect(await screen.findByRole('region', { name: 'Avisos' })).toHaveTextContent(
      'O tempo escolhido está a acabar',
    );

    warning = 'LATE';
    await vi.advanceTimersByTimeAsync(30_000);
    expect(await screen.findByText(/^O tempo acabou às 14:30\./)).toBeInTheDocument();
    // The hubs are read once; only the uses are asked again.
    expect(fetchMock.mock.calls.filter(([url]) => url === '/api/v1/hubs')).toHaveLength(1);
  });

  it('after a refresh with another use, names the hub of that use (BR7)', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    // Returned on another device and a new scooter picked up at Hub Bloco B within the 30 s.
    let current: Use = ACTIVE;
    const atHubB: Use = {
      ...ACTIVE,
      id: 12,
      scooterId: 2,
      scooterCode: 'TR-002',
      hubId: 2,
      expectedEndAt: '2026-12-08T15:00:00Z',
      returnWarning: 'ENDS_SOON',
    };
    useServer({
      'GET /api/v1/residents/3/uses': () => reply(200, [current]),
      'POST /api/v1/uses/12/return': () => reply(200, { ...atHubB, active: false }),
    });
    renderPage();
    await screen.findByRole('button', { name: 'Devolver no Hub Bloco A' });

    current = atHubB;
    await vi.advanceTimersByTimeAsync(30_000);

    expect(
      await screen.findByRole('button', { name: 'Devolver no Hub Bloco B' }),
    ).toBeInTheDocument();
    expect(screen.getByText('Hub').nextElementSibling).toHaveTextContent('Hub Bloco B');
    expect(screen.getByRole('region', { name: 'Avisos' })).toHaveTextContent(
      'devolva a trotinete no Hub Bloco B até às 15:00.',
    );
    await userEvent.click(screen.getByRole('button', { name: 'Devolver no Hub Bloco B' }));
    const [url, init] = fetchMock.mock.calls.find(([, i]) => i?.method === 'POST') ?? [];
    expect(url).toBe('/api/v1/uses/12/return');
    expect(JSON.parse(init?.body as string)).toEqual({ hubId: 2 });
  });

  it('announces a new warning to screen readers from a live region already on the page', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    let warning: Use['returnWarning'] = null;
    useServer({
      'GET /api/v1/residents/3/uses': () => reply(200, [{ ...ACTIVE, returnWarning: warning }]),
    });
    const { container } = render(
      <MemoryRouter>
        <CurrentUsePage residentId={3} />
      </MemoryRouter>,
    );
    await screen.findByRole('button', { name: 'Devolver no Hub Bloco A' });
    const live = container.querySelector('[aria-live="polite"]');
    expect(live).not.toBeNull();
    expect(live).toBeEmptyDOMElement();

    warning = 'ENDS_SOON';
    await vi.advanceTimersByTimeAsync(30_000);

    await screen.findByRole('region', { name: 'Avisos' });
    expect(container.querySelector('[aria-live="polite"]')).toBe(live);
    expect(live).toHaveTextContent('O tempo escolhido está a acabar');
  });

  // --- US04: the scooter's lock ends the use ---

  it('while the scooter is away, asks to lock it at the hub and has no button (US04)', async () => {
    useActiveUse({ awaitingLock: true });
    renderPage();

    expect(
      await screen.findByText(/^Tranque a trotinete no Hub Bloco A para terminar a utilização\./),
    ).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Devolver/ })).not.toBeInTheDocument();
  });

  it('says the scooter was returned, and the fine, within 5 s of locking it (US04, BR8)', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    let uses: Use[] = [{ ...ACTIVE, awaitingLock: true }, PREVIOUS];
    useServer({ 'GET /api/v1/residents/3/uses': () => reply(200, uses) });
    renderPage();
    await screen.findByText(/^Tranque a trotinete/);

    uses = [returned(14, 280), PREVIOUS];
    await vi.advanceTimersByTimeAsync(5_000);

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Trotinete devolvida com 14 min de atraso. Coima: 2,80 €.',
    );
    expect(screen.getByText('Não tem nenhuma utilização em curso.')).toBeInTheDocument();
  });

  it('does not say a scooter declared lost was returned (US12)', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    let uses: Use[] = [ACTIVE];
    useServer({ 'GET /api/v1/residents/3/uses': () => reply(200, uses) });
    renderPage();
    await screen.findByRole('button', { name: 'Devolver no Hub Bloco A' });

    uses = [{ ...returned(2880, 5000), lost: true }];
    await vi.advanceTimersByTimeAsync(30_000);

    const status = await screen.findByRole('status');
    expect(status).toHaveTextContent(
      'O franqueado deu a trotinete como perdida. Coima por atraso: 50,00 €. Veja a coima por perda no Histórico.',
    );
    expect(status).not.toHaveTextContent('devolvida');
  });

  it('shows the button again when the scooter stops sending its signal (US04)', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    let awaitingLock = true;
    useServer({
      'GET /api/v1/residents/3/uses': () => reply(200, [{ ...ACTIVE, awaitingLock }]),
    });
    renderPage();
    await screen.findByText(/^Tranque a trotinete/);

    awaitingLock = false;
    await vi.advanceTimersByTimeAsync(5_000);

    expect(
      await screen.findByRole('button', { name: 'Devolver no Hub Bloco A' }),
    ).toBeInTheDocument();
    expect(screen.queryByText(/^Tranque a trotinete/)).not.toBeInTheDocument();
  });

  it('stops asking once the scooter is returned', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    renderPage();
    await giveBack();
    await screen.findByRole('status');
    const asked = fetchMock.mock.calls.length;

    await vi.advanceTimersByTimeAsync(90_000);

    expect(fetchMock.mock.calls).toHaveLength(asked);
  });

  it('keeps the use on screen when a refresh fails', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    let fail = false;
    useServer({
      'GET /api/v1/residents/3/uses': () =>
        fail ? reply(500) : reply(200, [{ ...ACTIVE, returnWarning: 'ENDS_SOON' }]),
    });
    renderPage();
    await screen.findByRole('region', { name: 'Avisos' });

    fail = true;
    await vi.advanceTimersByTimeAsync(30_000);

    expect(screen.getByRole('button', { name: 'Devolver no Hub Bloco A' })).toBeInTheDocument();
    expect(screen.getByRole('region', { name: 'Avisos' })).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('says when there is no use in progress and links to Levantar', async () => {
    useServer({ 'GET /api/v1/residents/3/uses': () => reply(200, [PREVIOUS]) });
    renderPage();

    expect(await screen.findByText('Não tem nenhuma utilização em curso.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Levantar' })).toHaveAttribute('href', '/levantar');
    expect(screen.queryByRole('button', { name: /Devolver/ })).not.toBeInTheDocument();
  });

  it('says the same for a resident who never used a scooter', async () => {
    useServer({ 'GET /api/v1/residents/3/uses': () => reply(200, []) });
    renderPage();

    expect(await screen.findByText('Não tem nenhuma utilização em curso.')).toBeInTheDocument();
  });

  it('shows the scooter, hub, start, expected end and amount paid of the use in progress', async () => {
    renderPage();

    await screen.findByRole('button', { name: 'Devolver no Hub Bloco A' });
    expect(screen.getByText('Trotinete').nextElementSibling).toHaveTextContent('TR-001');
    expect(screen.getByText('Hub').nextElementSibling).toHaveTextContent('Hub Bloco A');
    expect(screen.getByText('Início').nextElementSibling).toHaveTextContent('13:30');
    expect(screen.getByText('Fim previsto').nextElementSibling).toHaveTextContent('14:30');
    expect(screen.getByText('Pago').nextElementSibling).toHaveTextContent('3,00 €');
    expect(screen.queryByText('TR-002')).not.toBeInTheDocument();
  });

  it('reads the uses of the resident in the session with the bearer token', async () => {
    renderPage();

    await screen.findByRole('button', { name: 'Devolver no Hub Bloco A' });
    const [, init] = fetchMock.mock.calls.find(([url]) => url === '/api/v1/residents/3/uses') ?? [];
    expect((init?.headers as Record<string, string>).Authorization).toBe('Bearer token-123');
  });

  it('returns the scooter at the pick-up hub (BR7)', async () => {
    renderPage();

    await giveBack();

    await screen.findByRole('status');
    const [url, init] = fetchMock.mock.calls.find(([, i]) => i?.method === 'POST') ?? [];
    expect(url).toBe('/api/v1/uses/11/return');
    expect(JSON.parse(init?.body as string)).toEqual({ hubId: 1 });
    expect((init?.headers as Record<string, string>).Authorization).toBe('Bearer token-123');
  });

  it('on time: no fine, and then no use in progress', async () => {
    renderPage();

    await giveBack();

    expect(await screen.findByRole('status')).toHaveTextContent('Trotinete devolvida. Sem coima.');
    expect(screen.getByText('Não tem nenhuma utilização em curso.')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Devolver/ })).not.toBeInTheDocument();
  });

  it('on time with no fine recorded at all: no fine', async () => {
    useServer({ 'POST /api/v1/uses/11/return': () => reply(200, returned(0, null)) });
    renderPage();

    await giveBack();

    expect(await screen.findByRole('status')).toHaveTextContent('Trotinete devolvida. Sem coima.');
  });

  it('less than 10 min late: the delay, but no fine (BR8)', async () => {
    useServer({ 'POST /api/v1/uses/11/return': () => reply(200, returned(5, 0)) });
    renderPage();

    await giveBack();

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Trotinete devolvida com 5 min de atraso. Sem coima (só a partir de 10 min).',
    );
  });

  it('10 min late or more: the delay and the fine (BR8)', async () => {
    useServer({ 'POST /api/v1/uses/11/return': () => reply(200, returned(14, 280)) });
    renderPage();

    await giveBack();

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Trotinete devolvida com 14 min de atraso. Coima: 2,80 €.',
    );
  });

  it('shows the server refusal as it comes and lets the resident try again', async () => {
    useServer({
      'POST /api/v1/uses/11/return': () =>
        reply(409, { detail: 'A trotinete tem de ser devolvida no hub onde foi levantada' }),
    });
    renderPage();

    await giveBack();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'A trotinete tem de ser devolvida no hub onde foi levantada',
    );
    expect(screen.getByRole('button', { name: 'Devolver no Hub Bloco A' })).toBeEnabled();
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });

  it('says when the uses cannot be loaded', async () => {
    useServer({ 'GET /api/v1/residents/3/uses': () => reply(500, { detail: 'Erro interno' }) });
    renderPage();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar a utilização: Erro interno',
    );
  });

  it('says when the hubs cannot be loaded', async () => {
    useServer({ 'GET /api/v1/hubs': () => reply(500, { detail: 'Erro interno' }) });
    renderPage();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar a utilização: Erro interno',
    );
  });
});
