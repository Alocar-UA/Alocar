import { act, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MapPage } from './MapPage';
import type { FleetHub, Hub, ScooterPosition } from './api';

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

/**
 * Vale da Ria (franchise 1) and its residence Quinta das Acácias (subfleet 10): Hub Bloco A is on the
 * map, Hub Novo is not. TR-001 is at its hub, TR-004 is away (possible theft), TR-006 never reported.
 */
function fakeBackend() {
  const state = {
    positions: [
      position(1, 'TR-001', 'AVAILABLE', [40.631, -8.659], 0),
      position(4, 'TR-004', 'POSSIBLE_THEFT', [40.64, -8.65], 15),
      position(6, 'TR-006', 'AVAILABLE', null),
    ],
    failPositions: false,
  };
  const hubs = [fleetHub(100, 'Hub Bloco A', [40.631, -8.659]), fleetHub(101, 'Hub Novo', null)];
  const urls: string[] = [];

  const json = (status: number, body: unknown) =>
    Promise.resolve({ ok: status < 400, status, json: () => Promise.resolve(body) });

  const fetchMock = vi.fn((url: string) => {
    urls.push(url);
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

  return { fetchMock, state, urls };
}

let backend: ReturnType<typeof fakeBackend>;

function markers() {
  return screen.queryAllByTestId('scooter-marker');
}

function markerOf(code: string) {
  return markers().find((marker) => marker.textContent?.includes(code));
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
});
