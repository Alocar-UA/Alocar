import { act, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MapPage } from './MapPage';
import type { FleetHub, Hub, OverdueUse, ScooterAlert, ScooterPosition } from './api';

vi.mock('react-leaflet', () => import('./testing/reactLeafletMock'));

function position(
  scooterId: number,
  scooterCode: string,
  status: ScooterPosition['status'],
  at: [number, number] | null,
  speedKmh: number | null = null,
): ScooterPosition {
  return {
    scooterId,
    scooterCode,
    status,
    hubId: 100,
    hubName: 'Hub Bloco A',
    latitude: at ? at[0] : null,
    longitude: at ? at[1] : null,
    speedKmh,
    recordedAt: at ? '2026-11-23T09:00:05Z' : null,
  };
}

function fleetHub(id: number, name: string, at: [number, number] | null): FleetHub {
  return {
    id,
    name,
    block: 'A',
    capacity: 4,
    subfleetId: 10,
    subfleetName: 'Residencial Quinta das Acácias',
    openingTime: null,
    closingTime: null,
    openDays: [],
    scooters: [],
    latitude: at ? at[0] : null,
    longitude: at ? at[1] : null,
  };
}

function alert(
  id: number,
  kind: ScooterAlert['kind'],
  scooterCode: string,
  speedKmh: number | null,
): ScooterAlert {
  return {
    id,
    kind,
    status: 'OPEN',
    scooterId: Number(scooterCode.slice(3)),
    scooterCode,
    scooterStatus: kind === 'THEFT' ? 'POSSIBLE_THEFT' : 'AVAILABLE',
    hubId: 100,
    hubName: 'Hub Bloco A',
    openedAt: '2026-11-23T09:00:05Z',
    latitude: 40.64,
    longitude: -8.65,
    speedKmh,
    closedAt: null,
    ticketId: null,
  };
}

function overdue(useId: number, scooterCode: string, lostAt: string | null): OverdueUse {
  return {
    useId,
    residentName: 'Tiago Mendes',
    scooterId: Number(scooterCode.slice(3)),
    scooterCode,
    scooterStatus: lostAt ? 'RETIRED' : 'IN_USE',
    hubId: 100,
    hubName: 'Hub Bloco A',
    expectedEndAt: '2026-11-23T09:05:00Z',
    lateMinutes: 48 * 60 + 5,
    lostAt,
    lossFineWaivableUntil: lostAt ? '2026-12-02T09:10:00Z' : null,
    lossFineWaived: false,
  };
}

/** SCRUM-1019: a lost scooter whose loss fine was waived, waiting for a place at its full hub. */
function waiting(useId: number, scooterCode: string): OverdueUse {
  return {
    ...overdue(useId, scooterCode, '2026-11-25T09:10:00Z'),
    lossFineWaivableUntil: null,
    lossFineWaived: true,
  };
}

/**
 * Vale da Ria (franchise 1) and its residence Quinta das Acácias (subfleet 10): Hub Bloco A is on the
 * map, Hub Novo is not. TR-001 is at its hub, TR-004 is away (possible theft), TR-006 never reported.
 * Open alerts: TR-004 may have been stolen (alert 40), TR-005 went at 41 km/h (alert 50). Not
 * returned: TR-001 is 48 h late (use 70); TR-002 was declared lost (use 71); TR-003's loss fine was
 * waived but Hub Bloco A had no place for it (use 72). With `hubFull`, a waiver leaves the scooter
 * waiting. Tests can make the next action fail with `failNext`.
 */
function fakeBackend() {
  const state = {
    positions: [
      position(1, 'TR-001', 'AVAILABLE', [40.631, -8.659], 0),
      position(4, 'TR-004', 'POSSIBLE_THEFT', [40.64, -8.65], 15),
      position(6, 'TR-006', 'AVAILABLE', null),
    ],
    failPositions: false,
    alerts: [alert(40, 'THEFT', 'TR-004', 15), alert(50, 'SPEEDING', 'TR-005', 41)],
    overdue: [
      overdue(70, 'TR-001', null),
      overdue(71, 'TR-002', '2026-11-25T09:10:00Z'),
      waiting(72, 'TR-003'),
    ],
    hubFull: false,
    /** Scooters with an open maintenance ticket: when they come back they go to maintenance (BR11). */
    withTicket: [] as string[],
    failNext: null as { status: number; detail: string } | null,
    route: [
      { latitude: 40.632, longitude: -8.658, speedKmh: 12, recordedAt: '2026-11-23T09:00:05Z' },
      { latitude: 40.64, longitude: -8.65, speedKmh: 15, recordedAt: '2026-11-23T09:00:10Z' },
    ],
  };
  const statusWhenBack = (code: string) =>
    state.withTicket.includes(code) ? 'MAINTENANCE' : 'AVAILABLE';
  const hubs = [fleetHub(100, 'Hub Bloco A', [40.631, -8.659]), fleetHub(101, 'Hub Novo', null)];
  const urls: string[] = [];
  const posts: string[] = [];

  const json = (status: number, body: unknown) =>
    Promise.resolve({ ok: status < 400, status, json: () => Promise.resolve(body) });

  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    urls.push(url);
    if (init?.method === 'POST') {
      posts.push(url);
      if (state.failNext) {
        const failure = state.failNext;
        state.failNext = null;
        return json(failure.status, { status: failure.status, detail: failure.detail });
      }
      const action = url.match(/^\/api\/v1\/alerts\/(\d+)\/(recovery|loss|dismissal|ticket)$/);
      if (action) {
        const closed = state.alerts.find((a) => a.id === Number(action[1]))!;
        state.alerts = state.alerts.filter((a) => a !== closed);
        if (action[2] === 'ticket') {
          return json(201, { id: 900, scooterCode: closed.scooterCode });
        }
        const status = { recovery: 'RECOVERED', loss: 'LOST', dismissal: 'DISMISSED' }[action[2]];
        const scooterStatus =
          action[2] === 'recovery' ? statusWhenBack(closed.scooterCode) : closed.scooterStatus;
        return json(200, { ...closed, status, scooterStatus });
      }
      const use = url.match(/^\/api\/v1\/uses\/(\d+)\/(loss|loss-waiver|lost-scooter-return)$/);
      if (use) {
        const found = state.overdue.find((u) => u.useId === Number(use[1]))!;
        if (use[2] === 'loss-waiver' && state.hubFull) {
          const waived = { ...found, lossFineWaivableUntil: null, lossFineWaived: true };
          state.overdue = state.overdue.map((u) => (u === found ? waived : u));
          return json(200, waived);
        }
        if (use[2] === 'loss-waiver' || use[2] === 'lost-scooter-return') {
          state.overdue = state.overdue.filter((u) => u !== found);
          return json(200, { ...found, scooterStatus: statusWhenBack(found.scooterCode) });
        }
        const lost = {
          ...found,
          scooterStatus: 'RETIRED' as const,
          lostAt: '2026-11-25T09:10:00Z',
        };
        lost.lossFineWaivableUntil = '2026-12-02T09:10:00Z';
        state.overdue = state.overdue.map((u) => (u === found ? lost : u));
        return json(200, lost);
      }
    }
    if (url === '/api/v1/alerts/40/route') {
      return json(200, state.route);
    }
    if (
      url === '/api/v1/franchises/1/overdue-uses' ||
      url === '/api/v1/subfleets/10/overdue-uses'
    ) {
      return json(200, state.overdue);
    }
    if (url === '/api/v1/franchises/1/alerts' || url === '/api/v1/subfleets/10/alerts') {
      return json(200, state.alerts);
    }
    if (
      url === '/api/v1/franchises/1/scooter-positions' ||
      url === '/api/v1/subfleets/10/scooter-positions'
    ) {
      return state.failPositions
        ? json(503, { status: 503, detail: 'Serviço indisponível' })
        : json(200, state.positions);
    }
    if (url === '/api/v1/franchises/1/hubs') {
      return json(200, hubs);
    }
    if (url === '/api/v1/hubs') {
      const residentHubs: Partial<Hub>[] = hubs.map(({ id, name, latitude, longitude }) => ({
        id,
        name,
        latitude,
        longitude,
      }));
      return json(200, residentHubs);
    }
    return json(200, []);
  });

  return { fetchMock, state, urls, posts };
}

let backend: ReturnType<typeof fakeBackend>;

function markers() {
  return screen.queryAllByTestId('scooter-marker');
}

function markerOf(code: string) {
  return markers().find((marker) => marker.textContent?.includes(code));
}

function alertRow(code: string) {
  const table = screen.getByRole('table', { name: 'Alertas abertos' });
  return within(table).getByRole('row', { name: new RegExp(code) });
}

async function findAlertRow(code: string) {
  const table = await screen.findByRole('table', { name: 'Alertas abertos' });
  return within(table).getByRole('row', { name: new RegExp(code) });
}

function overdueRow(code: string) {
  const table = screen.getByRole('table', { name: 'Trotinetes não devolvidas' });
  return within(table).getByRole('row', { name: new RegExp(code) });
}

async function findOverdueRow(code: string) {
  const table = await screen.findByRole('table', { name: 'Trotinetes não devolvidas' });
  return within(table).getByRole('row', { name: new RegExp(code) });
}

function user() {
  return userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
}

function scooterRow(code: string) {
  const table = screen.getByRole('table', { name: 'Trotinetes da frota' });
  return within(table).getByRole('row', { name: new RegExp(code) });
}

describe('MapPage (US12)', () => {
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    backend = fakeBackend();
    vi.stubGlobal('fetch', backend.fetchMock);
  });

  afterEach(() => {
    vi.restoreAllMocks();
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('shows each scooter of the franchise at its last position, coloured by its state', async () => {
    render(<MapPage franchiseId={1} />);

    expect(await screen.findByTestId('map')).toBeInTheDocument();
    expect(markers()).toHaveLength(2);
    expect(markerOf('TR-001')).toHaveAttribute('data-center', '40.631,-8.659');
    expect(markerOf('TR-001')).toHaveAttribute('data-color', 'green');
    expect(markerOf('TR-004')).toHaveAttribute('data-color', 'red');
    expect(markerOf('TR-004')).toHaveTextContent('TR-004 · possível roubo · 15 km/h');
  });

  it('lists every scooter with its last reading, and those that never reported', async () => {
    render(<MapPage franchiseId={1} />);

    expect(await screen.findByRole('table', { name: 'Trotinetes da frota' })).toBeInTheDocument();
    expect(scooterRow('TR-004')).toHaveTextContent('possível roubo');
    expect(scooterRow('TR-004')).toHaveTextContent('Hub Bloco A');
    expect(scooterRow('TR-004')).toHaveTextContent('15 km/h');
    expect(scooterRow('TR-006')).toHaveTextContent('Sem leituras');
  });

  it('opens on every hub and every scooter seen', async () => {
    render(<MapPage franchiseId={1} />);

    expect(await screen.findByTestId('map')).toHaveAttribute(
      'data-bounds',
      JSON.stringify([
        [40.631, -8.659],
        [40.631, -8.659],
        [40.64, -8.65],
      ]),
    );
  });

  it('opens close on the only place it knows', async () => {
    backend.state.positions = [position(6, 'TR-006', 'AVAILABLE', null)];
    render(<MapPage franchiseId={1} />);

    const map = await screen.findByTestId('map');
    expect(map).toHaveAttribute('data-center', '40.631,-8.659');
    expect(map).toHaveAttribute('data-zoom', '17');
  });

  it('sends the tile server only the origin of the page, as its usage policy asks', async () => {
    render(<MapPage franchiseId={1} />);

    expect(await screen.findByTestId('tiles')).toHaveAttribute(
      'data-referrer-policy',
      'strict-origin-when-cross-origin',
    );
  });

  it('draws the 50 m area of each hub that is on the map', async () => {
    render(<MapPage franchiseId={1} />);

    await screen.findByTestId('map');
    const areas = await screen.findAllByTestId('hub-area');
    expect(areas).toHaveLength(1);
    expect(areas[0]).toHaveAttribute('data-center', '40.631,-8.659');
    expect(areas[0]).toHaveAttribute('data-radius', '50');
  });

  it('asks for the positions again every 5 seconds', async () => {
    render(<MapPage franchiseId={1} />);
    await screen.findByTestId('map');

    backend.state.positions = [position(1, 'TR-001', 'IN_USE', [40.6325, -8.657], 18)];
    await act(() => vi.advanceTimersByTimeAsync(5000));

    expect(markers()).toHaveLength(1);
    expect(markerOf('TR-001')).toHaveAttribute('data-center', '40.6325,-8.657');
    expect(markerOf('TR-001')).toHaveAttribute('data-color', 'blue');
  });

  it('stops asking when the page is closed', async () => {
    const { unmount } = render(<MapPage franchiseId={1} />);
    await screen.findByTestId('map');

    unmount();
    const asked = backend.urls.length;
    await act(() => vi.advanceTimersByTimeAsync(15000));

    expect(backend.urls).toHaveLength(asked);
  });

  it('keeps the last positions and says so when a refresh fails', async () => {
    render(<MapPage franchiseId={1} />);
    await screen.findByTestId('map');

    backend.state.failPositions = true;
    await act(() => vi.advanceTimersByTimeAsync(5000));

    expect(screen.getByRole('alert')).toHaveTextContent(
      'Não foi possível atualizar o mapa: Serviço indisponível',
    );
    expect(markers()).toHaveLength(2);

    backend.state.failPositions = false;
    await act(() => vi.advanceTimersByTimeAsync(5000));
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('shows the manager only the scooters and hubs of the residence (BR12)', async () => {
    render(<MapPage subfleetId={10} />);

    await screen.findByTestId('map');
    expect(markers()).toHaveLength(2);
    expect(backend.urls).toContain('/api/v1/subfleets/10/scooter-positions');
    expect(backend.urls).toContain('/api/v1/hubs');
    expect(backend.urls.some((url) => url.startsWith('/api/v1/franchises/'))).toBe(false);
  });

  it('says why the map could not be loaded', async () => {
    backend.state.failPositions = true;
    render(<MapPage franchiseId={1} />);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar o mapa: Serviço indisponível',
    );
    expect(screen.queryByTestId('map')).not.toBeInTheDocument();
  });

  // --- alerts (BR10, revised) ---

  it('lists the open alerts of the franchise', async () => {
    render(<MapPage franchiseId={1} />);

    expect(await screen.findByRole('table', { name: 'Alertas abertos' })).toBeInTheDocument();
    expect(alertRow('TR-004')).toHaveTextContent('Possível roubo');
    expect(alertRow('TR-004')).toHaveTextContent('Hub Bloco A');
    expect(alertRow('TR-005')).toHaveTextContent('Excesso de velocidade: 41 km/h');
  });

  it('the franchisee marks a possibly stolen scooter as recovered', async () => {
    render(<MapPage franchiseId={1} />);
    const row = await findAlertRow('TR-004');

    expect(within(row).queryByRole('button', { name: 'Descartar' })).not.toBeInTheDocument();
    await user().click(within(row).getByRole('button', { name: 'Recuperada' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'TR-004 recuperada: está disponível outra vez',
    );
    expect(backend.posts).toEqual(['/api/v1/alerts/40/recovery']);
    expect(
      within(screen.getByRole('table', { name: 'Alertas abertos' })).queryByRole('row', {
        name: /TR-004/,
      }),
    ).not.toBeInTheDocument();
  });

  it('a recovered scooter with an open ticket is in maintenance (BR11)', async () => {
    backend.state.withTicket = ['TR-004'];
    render(<MapPage franchiseId={1} />);
    const row = await findAlertRow('TR-004');

    await user().click(within(row).getByRole('button', { name: 'Recuperada' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'TR-004 recuperada: está em manutenção, com um ticket aberto',
    );
  });

  it('the franchisee gives a stolen scooter up as lost after confirming', async () => {
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(true);
    render(<MapPage franchiseId={1} />);
    const row = await findAlertRow('TR-004');

    await user().click(within(row).getByRole('button', { name: 'Perdida' }));

    expect(confirm).toHaveBeenCalledWith(
      'Dar a TR-004 como perdida? Sai da frota e não volta a ser usada.',
    );
    expect(await screen.findByRole('status')).toHaveTextContent(
      'TR-004 dada como perdida: saiu da frota',
    );
    expect(backend.posts).toEqual(['/api/v1/alerts/40/loss']);
  });

  it('a stolen scooter stays in the fleet when the franchisee does not confirm', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(false);
    render(<MapPage franchiseId={1} />);
    const row = await findAlertRow('TR-004');

    await user().click(within(row).getByRole('button', { name: 'Perdida' }));

    expect(backend.posts).toEqual([]);
  });

  it('the franchisee dismisses a speeding alert or sends the scooter to maintenance', async () => {
    render(<MapPage franchiseId={1} />);
    const row = await findAlertRow('TR-005');

    expect(within(row).queryByRole('button', { name: 'Recuperada' })).not.toBeInTheDocument();
    await user().click(within(row).getByRole('button', { name: 'Abrir ticket' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Ticket de manutenção aberto para a TR-005',
    );
    expect(backend.posts).toEqual(['/api/v1/alerts/50/ticket']);
    expect(
      within(screen.getByRole('table', { name: 'Alertas abertos' })).queryByRole('row', {
        name: /TR-005/,
      }),
    ).not.toBeInTheDocument();
  });

  it('a dismissed speeding alert leaves the list', async () => {
    render(<MapPage franchiseId={1} />);
    const row = await findAlertRow('TR-005');

    await user().click(within(row).getByRole('button', { name: 'Descartar' }));

    expect(await screen.findByRole('status')).toHaveTextContent('Alerta da TR-005 descartado');
    expect(backend.posts).toEqual(['/api/v1/alerts/50/dismissal']);
  });

  it('says why an action was refused', async () => {
    render(<MapPage franchiseId={1} />);
    const row = await findAlertRow('TR-005');
    backend.state.failNext = { status: 409, detail: 'A trotinete já tem um ticket aberto' };

    await user().click(within(row).getByRole('button', { name: 'Abrir ticket' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível tratar o alerta: A trotinete já tem um ticket aberto',
    );
    expect(alertRow('TR-005')).toBeInTheDocument();
  });

  it('a new alert shows up at the next refresh', async () => {
    backend.state.alerts = [];
    render(<MapPage franchiseId={1} />);
    expect(await screen.findByText('Não há alertas abertos.')).toBeInTheDocument();

    backend.state.alerts = [alert(41, 'THEFT', 'TR-002', 12)];
    await act(() => vi.advanceTimersByTimeAsync(5000));

    expect(alertRow('TR-002')).toHaveTextContent('Possível roubo');
  });

  it('the manager reads the alerts of the residence without acting on them (BR12)', async () => {
    render(<MapPage subfleetId={10} />);

    expect(await screen.findByRole('table', { name: 'Alertas abertos' })).toBeInTheDocument();
    expect(backend.urls).toContain('/api/v1/subfleets/10/alerts');
    expect(within(alertRow('TR-004')).queryByRole('button')).not.toBeInTheDocument();
    expect(within(alertRow('TR-005')).queryByRole('button')).not.toBeInTheDocument();
  });

  // --- scooters not returned (decided by the PO on 13/12/2026) ---

  it('lists the scooters not returned for 48 hours and those declared lost', async () => {
    render(<MapPage franchiseId={1} />);

    const late = await findOverdueRow('TR-001');
    expect(late).toHaveTextContent('Não devolvida');
    expect(late).toHaveTextContent('Tiago Mendes');
    expect(late).toHaveTextContent('48 h 5 min');
    const lost = overdueRow('TR-002');
    expect(lost).toHaveTextContent('Perdida');
    expect(lost).toHaveTextContent(new Date('2026-12-02T09:10:00Z').toLocaleString('pt-PT'));
  });

  it('tells the franchisee that a lost scooter back within 14 days gets its loss fine waived', async () => {
    render(<MapPage franchiseId={1} />);

    await findOverdueRow('TR-001');
    expect(screen.getByText(/Se a trotinete voltar inteira dentro de 14 dias/)).toBeInTheDocument();
  });

  it('the franchisee declares a scooter lost after confirming', async () => {
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(true);
    render(<MapPage franchiseId={1} />);
    const row = await findOverdueRow('TR-001');

    await user().click(within(row).getByRole('button', { name: 'Dar como perdida' }));

    expect(confirm).toHaveBeenCalledWith(
      'Dar a TR-001 como perdida? Tiago Mendes paga a coima por atraso e a coima por perda.',
    );
    expect(await screen.findByRole('status')).toHaveTextContent(
      'TR-001 dada como perdida: coimas cobradas a Tiago Mendes',
    );
    expect(backend.posts).toEqual(['/api/v1/uses/70/loss']);
    expect(
      within(overdueRow('TR-001')).getByRole('button', { name: 'Perdoar coima' }),
    ).toBeInTheDocument();
  });

  it('nothing is charged when the franchisee does not confirm', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(false);
    render(<MapPage franchiseId={1} />);
    const row = await findOverdueRow('TR-001');

    await user().click(within(row).getByRole('button', { name: 'Dar como perdida' }));

    expect(backend.posts).toEqual([]);
  });

  it('the franchisee waives the loss fine of a scooter that came back, paid or still owed', async () => {
    render(<MapPage franchiseId={1} />);
    const row = await findOverdueRow('TR-002');

    await user().click(within(row).getByRole('button', { name: 'Perdoar coima' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Coima por perda da TR-002 perdoada a Tiago Mendes: a trotinete está disponível',
    );
    expect(backend.posts).toEqual(['/api/v1/uses/71/loss-waiver']);
    expect(
      within(screen.getByRole('table', { name: 'Trotinetes não devolvidas' })).queryByRole('row', {
        name: /TR-002/,
      }),
    ).not.toBeInTheDocument();
  });

  it('with the hub full, the loss fine is still waived and the scooter waits for a place', async () => {
    backend.state.hubFull = true;
    render(<MapPage franchiseId={1} />);
    const row = await findOverdueRow('TR-002');

    await user().click(within(row).getByRole('button', { name: 'Perdoar coima' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Coima por perda da TR-002 perdoada a Tiago Mendes: o hub está cheio, a trotinete espera por um lugar',
    );
    expect(overdueRow('TR-002')).toHaveTextContent('Coima perdoada; à espera de lugar no hub');
    expect(
      within(overdueRow('TR-002')).getByRole('button', { name: 'Pôr de volta no hub' }),
    ).toBeInTheDocument();
  });

  it('a lost scooter that comes back with an open ticket is in maintenance (BR11)', async () => {
    backend.state.withTicket = ['TR-002', 'TR-003'];
    render(<MapPage franchiseId={1} />);

    await user().click(
      within(await findOverdueRow('TR-002')).getByRole('button', { name: 'Perdoar coima' }),
    );
    expect(await screen.findByRole('status')).toHaveTextContent(
      'Coima por perda da TR-002 perdoada a Tiago Mendes: a trotinete está em manutenção, com um ticket aberto',
    );
    expect(
      within(screen.getByRole('table', { name: 'Trotinetes não devolvidas' })).queryByRole('row', {
        name: /TR-002/,
      }),
    ).not.toBeInTheDocument();

    await user().click(
      within(overdueRow('TR-003')).getByRole('button', { name: 'Pôr de volta no hub' }),
    );
    expect(
      await screen.findByText(
        'TR-003 voltou ao Hub Bloco A: está em manutenção, com um ticket aberto',
      ),
    ).toBeInTheDocument();
  });

  it('the franchisee puts a waiting scooter back once its hub has a place', async () => {
    render(<MapPage franchiseId={1} />);
    const row = await findOverdueRow('TR-003');
    expect(row).toHaveTextContent('Coima perdoada; à espera de lugar no hub');
    expect(within(row).queryByRole('button', { name: 'Perdoar coima' })).not.toBeInTheDocument();
    backend.state.failNext = {
      status: 409,
      detail: 'O hub está cheio: transfira uma trotinete antes de pôr esta de volta',
    };

    await user().click(within(row).getByRole('button', { name: 'Pôr de volta no hub' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível tratar a utilização: O hub está cheio: transfira uma trotinete antes de pôr esta de volta',
    );

    await user().click(within(row).getByRole('button', { name: 'Pôr de volta no hub' }));
    expect(await screen.findByRole('status')).toHaveTextContent(
      'TR-003 voltou ao Hub Bloco A: está disponível',
    );
    expect(backend.posts).toEqual([
      '/api/v1/uses/72/lost-scooter-return',
      '/api/v1/uses/72/lost-scooter-return',
    ]);
    expect(
      within(screen.getByRole('table', { name: 'Trotinetes não devolvidas' })).queryByRole('row', {
        name: /TR-003/,
      }),
    ).not.toBeInTheDocument();
  });

  it('says why a loss could not be declared', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    render(<MapPage franchiseId={1} />);
    const row = await findOverdueRow('TR-001');
    backend.state.failNext = { status: 409, detail: 'Ainda não passaram 48 horas de atraso' };

    await user().click(within(row).getByRole('button', { name: 'Dar como perdida' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível tratar a utilização: Ainda não passaram 48 horas de atraso',
    );
  });

  it('the manager sees the scooters not returned without acting on them (BR12)', async () => {
    render(<MapPage subfleetId={10} />);

    await findOverdueRow('TR-001');
    expect(backend.urls).toContain('/api/v1/subfleets/10/overdue-uses');
    expect(within(overdueRow('TR-001')).queryByRole('button')).not.toBeInTheDocument();
    expect(within(overdueRow('TR-002')).queryByRole('button')).not.toBeInTheDocument();
    expect(within(overdueRow('TR-003')).queryByRole('button')).not.toBeInTheDocument();
  });

  // --- the route of a possible theft (franchisee only, RGPD) ---

  it('the franchisee follows the route of a possibly stolen scooter', async () => {
    render(<MapPage franchiseId={1} />);
    const row = await findAlertRow('TR-004');

    await user().click(within(row).getByRole('button', { name: 'Ver percurso' }));

    expect(await screen.findByTestId('route')).toHaveAttribute(
      'data-positions',
      JSON.stringify([
        [40.632, -8.658],
        [40.64, -8.65],
      ]),
    );
    expect(screen.getByText(/Percurso da TR-004 desde o alerta: 2 leituras/)).toBeInTheDocument();
    expect(backend.urls).toContain('/api/v1/alerts/40/route');
  });

  it('the route keeps following the scooter every 5 seconds', async () => {
    render(<MapPage franchiseId={1} />);
    await user().click(
      within(await findAlertRow('TR-004')).getByRole('button', { name: 'Ver percurso' }),
    );
    await screen.findByTestId('route');

    backend.state.route = [
      ...backend.state.route,
      { latitude: 40.645, longitude: -8.645, speedKmh: 16, recordedAt: '2026-11-23T09:00:15Z' },
    ];
    await act(() => vi.advanceTimersByTimeAsync(5000));

    expect(screen.getByText(/Percurso da TR-004 desde o alerta: 3 leituras/)).toBeInTheDocument();
  });

  it('the route is hidden again', async () => {
    render(<MapPage franchiseId={1} />);
    await user().click(
      within(await findAlertRow('TR-004')).getByRole('button', { name: 'Ver percurso' }),
    );
    await screen.findByTestId('route');

    await user().click(screen.getByRole('button', { name: 'Esconder percurso' }));

    expect(screen.queryByTestId('route')).not.toBeInTheDocument();
  });

  it('the route goes away once the scooter is recovered', async () => {
    render(<MapPage franchiseId={1} />);
    const row = await findAlertRow('TR-004');
    await user().click(within(row).getByRole('button', { name: 'Ver percurso' }));
    await screen.findByTestId('route');

    await user().click(within(row).getByRole('button', { name: 'Recuperada' }));

    await screen.findByRole('status');
    expect(screen.queryByTestId('route')).not.toBeInTheDocument();
  });

  it('a speeding alert has no route', async () => {
    render(<MapPage franchiseId={1} />);

    expect(
      within(await findAlertRow('TR-005')).queryByRole('button', { name: 'Ver percurso' }),
    ).not.toBeInTheDocument();
  });
});
