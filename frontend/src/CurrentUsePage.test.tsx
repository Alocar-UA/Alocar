import { render, screen } from '@testing-library/react';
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
  signalLost: false,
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

/** Answers like the server: the resident's uses and the hubs. */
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

/** What the page says instead of a button: only the scooter's lock ends the use (US04). */
const LOCK_AT_HUB_A = /^Tranque a trotinete no Hub Bloco A para terminar a utilização\./;

/** The page is open, and then the server says that the use ended (its refresh runs every 5 s). */
async function useEndsAs(ended: Use) {
  vi.useFakeTimers({ shouldAdvanceTime: true });
  let uses: Use[] = [ACTIVE, PREVIOUS];
  fetchMock = server({ 'GET /api/v1/residents/3/uses': () => reply(200, uses) });
  vi.stubGlobal('fetch', fetchMock);
  renderPage();
  await screen.findByText(LOCK_AT_HUB_A);

  uses = [ended, PREVIOUS];
  await vi.advanceTimersByTimeAsync(5_000);
  return screen.findByRole('status');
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

    await screen.findByText(LOCK_AT_HUB_A);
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
    await screen.findByText(LOCK_AT_HUB_A);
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
    // Returned on another device and a new scooter picked up at Hub Bloco B before the next refresh.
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
    });
    renderPage();
    await screen.findByText(LOCK_AT_HUB_A);

    current = atHubB;
    await vi.advanceTimersByTimeAsync(30_000);

    expect(await screen.findByText(/^Tranque a trotinete no Hub Bloco B /)).toBeInTheDocument();
    expect(screen.getByText('Hub').nextElementSibling).toHaveTextContent('Hub Bloco B');
    expect(screen.getByRole('region', { name: 'Avisos' })).toHaveTextContent(
      'devolva a trotinete no Hub Bloco B até às 15:00.',
    );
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
    await screen.findByText(LOCK_AT_HUB_A);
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

  it('asks to lock the scooter at its hub and has no button (US04, BR7)', async () => {
    renderPage();

    expect(await screen.findByText(LOCK_AT_HUB_A)).toBeInTheDocument();
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });

  it('says the scooter was returned within 5 s of locking it, and then no use is in progress', async () => {
    const status = await useEndsAs(returned(0, 0));

    expect(status).toHaveTextContent('Trotinete devolvida. Sem coima.');
    expect(screen.getByText('Não tem nenhuma utilização em curso.')).toBeInTheDocument();
    expect(screen.queryByText(/^Tranque a trotinete/)).not.toBeInTheDocument();
  });

  it('on time with no fine recorded at all: no fine', async () => {
    expect(await useEndsAs(returned(0, null))).toHaveTextContent('Trotinete devolvida. Sem coima.');
  });

  it('less than 10 min late: the delay, but no fine (BR8)', async () => {
    expect(await useEndsAs(returned(5, 0))).toHaveTextContent(
      'Trotinete devolvida com 5 min de atraso. Sem coima (só a partir de 10 min).',
    );
  });

  it('10 min late or more: the delay and the fine (BR8)', async () => {
    expect(await useEndsAs(returned(14, 280))).toHaveTextContent(
      'Trotinete devolvida com 14 min de atraso. Coima: 2,80 €.',
    );
  });

  it('does not say a scooter declared lost was returned (US12)', async () => {
    const status = await useEndsAs({ ...returned(2880, 5000), lost: true });

    expect(status).toHaveTextContent(
      'O franqueado deu a trotinete como perdida. Coima por atraso: 50,00 €. Veja a coima por perda no Histórico.',
    );
    expect(status).not.toHaveTextContent('devolvida');
  });

  it('says that the use ended because the scooter lost its signal (US04)', async () => {
    const status = await useEndsAs({ ...returned(0, 0), signalLost: true });

    expect(status).toHaveTextContent(
      'A trotinete deixou de enviar sinal às 14:45 e a utilização terminou. Sem coima. Se ainda a tem, deixe-a no hub onde a levantou.',
    );
    expect(status).not.toHaveTextContent('devolvida');
  });

  it('says the fine until the last signal (US04, BR8)', async () => {
    expect(await useEndsAs({ ...returned(15, 300), signalLost: true })).toHaveTextContent(
      'A trotinete deixou de enviar sinal às 14:45 e a utilização terminou. Coima por 15 min de atraso: 3,00 €. Se ainda a tem,',
    );
  });

  it('stops asking once the scooter is returned', async () => {
    await useEndsAs(returned(0, 0));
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

    expect(screen.getByText(LOCK_AT_HUB_A)).toBeInTheDocument();
    expect(screen.getByRole('region', { name: 'Avisos' })).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('says when there is no use in progress and links to Levantar', async () => {
    useServer({ 'GET /api/v1/residents/3/uses': () => reply(200, [PREVIOUS]) });
    renderPage();

    expect(await screen.findByText('Não tem nenhuma utilização em curso.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Levantar' })).toHaveAttribute('href', '/levantar');
    expect(screen.queryByText(/^Tranque a trotinete/)).not.toBeInTheDocument();
  });

  it('says the same for a resident who never used a scooter', async () => {
    useServer({ 'GET /api/v1/residents/3/uses': () => reply(200, []) });
    renderPage();

    expect(await screen.findByText('Não tem nenhuma utilização em curso.')).toBeInTheDocument();
  });

  it('shows the scooter, hub, start, expected end and amount paid of the use in progress', async () => {
    renderPage();

    await screen.findByText(LOCK_AT_HUB_A);
    expect(screen.getByText('Trotinete').nextElementSibling).toHaveTextContent('TR-001');
    expect(screen.getByText('Hub').nextElementSibling).toHaveTextContent('Hub Bloco A');
    expect(screen.getByText('Início').nextElementSibling).toHaveTextContent('13:30');
    expect(screen.getByText('Fim previsto').nextElementSibling).toHaveTextContent('14:30');
    expect(screen.getByText('Pago').nextElementSibling).toHaveTextContent('3,00 €');
    expect(screen.queryByText('TR-002')).not.toBeInTheDocument();
  });

  it('reads the uses of the resident in the session with the bearer token', async () => {
    renderPage();

    await screen.findByText(LOCK_AT_HUB_A);
    const [, init] = fetchMock.mock.calls.find(([url]) => url === '/api/v1/residents/3/uses') ?? [];
    expect((init?.headers as Record<string, string>).Authorization).toBe('Bearer token-123');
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
