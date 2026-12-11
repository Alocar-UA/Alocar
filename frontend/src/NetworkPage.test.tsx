import { fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { NetworkPage } from './NetworkPage';
import type { FranchiseTotals } from './api';

function franchise(
  franchiseId: number,
  city: string,
  values: Partial<FranchiseTotals> = {},
): FranchiseTotals {
  return {
    franchiseId,
    city,
    subfleets: 0,
    scooters: 0,
    uses: 0,
    usedMinutes: 0,
    revenueCents: 0,
    finesPaidCents: 0,
    finesOwedCents: 0,
    refusedForLackOfScooters: 0,
    ...values,
  };
}

/** Three cities, by city; Serra Clara has no residences yet. Without dates: the month so far. */
const NETWORK = [
  franchise(2, 'Porto Sereno', {
    subfleets: 1,
    scooters: 3,
    uses: 6,
    usedMinutes: 240,
    revenueCents: 1200,
  }),
  franchise(3, 'Serra Clara'),
  franchise(1, 'Vale da Ria', {
    subfleets: 4,
    scooters: 4,
    uses: 2,
    usedMinutes: 95,
    revenueCents: 450,
    finesPaidCents: 300,
    finesOwedCents: 280,
    refusedForLackOfScooters: 1,
  }),
];

function fakeBackend(franchises: FranchiseTotals[] = NETWORK) {
  const urls: string[] = [];
  const json = (status: number, body: unknown) =>
    Promise.resolve({ ok: status < 400, status, json: () => Promise.resolve(body) });
  const fetchMock = vi.fn((url: string) => {
    urls.push(url);
    const [path, query = ''] = url.split('?');
    if (path !== '/api/v1/network/indicators') {
      return json(404, { status: 404, detail: `Sem rota para ${url}` });
    }
    const params = new URLSearchParams(query);
    const from = params.get('from') ?? '2026-11-01';
    const to = params.get('to') ?? '2026-11-23';
    if (to < from) {
      return json(400, {
        status: 400,
        detail: 'A data de fim não pode ser anterior à data de início',
      });
    }
    return json(200, { from, to, franchises });
  });
  return { fetchMock, urls };
}

let backend: ReturnType<typeof fakeBackend>;

function cellsOf(table: HTMLElement) {
  return within(table)
    .getAllByRole('row')
    .map((row) => Array.from(row.querySelectorAll('th, td')).map((cell) => cell.textContent));
}

function useBackend(franchises?: FranchiseTotals[]) {
  backend = fakeBackend(franchises);
  vi.stubGlobal('fetch', backend.fetchMock);
}

describe('NetworkPage (US17)', () => {
  beforeEach(() => useBackend());

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the franchises side by side, by city, with the network total', async () => {
    render(<NetworkPage />);

    const table = await screen.findByRole('table', {
      name: 'Indicadores da rede de 01/11/2026 a 23/11/2026',
    });
    const euros = (text: string) => text.replace(' ', ' ');
    expect(cellsOf(table)).toEqual([
      [
        'Franquia',
        'Subfrotas',
        'Trotinetes',
        'Utilizações',
        'Utilizações por trotinete',
        'Minutos de uso',
        'Receita',
        'Coimas pagas',
        'Coimas em dívida',
        'Pedidos recusados por falta de trotinetes',
      ],
      [
        'Porto Sereno',
        '1',
        '3',
        '6',
        '2,0',
        '240',
        euros('12,00 €'),
        euros('0,00 €'),
        euros('0,00 €'),
        '0',
      ],
      [
        'Serra Clara',
        '0',
        '0',
        '0',
        '—',
        '0',
        euros('0,00 €'),
        euros('0,00 €'),
        euros('0,00 €'),
        '0',
      ],
      [
        'Vale da Ria',
        '4',
        '4',
        '2',
        '0,5',
        '95',
        euros('4,50 €'),
        euros('3,00 €'),
        euros('2,80 €'),
        '1',
      ],
      [
        'Rede',
        '5',
        '7',
        '8',
        '1,1',
        '335',
        euros('16,50 €'),
        euros('3,00 €'),
        euros('2,80 €'),
        '1',
      ],
    ]);
    expect(backend.urls).toEqual(['/api/v1/network/indicators']);
  });

  it('shows another period when asked', async () => {
    render(<NetworkPage />);
    await screen.findByRole('table', { name: /de 01\/11\/2026 a 23\/11\/2026/ });

    fireEvent.change(screen.getByLabelText('De'), { target: { value: '2026-10-01' } });
    fireEvent.change(screen.getByLabelText('Até'), { target: { value: '2026-10-31' } });
    await userEvent.click(screen.getByRole('button', { name: 'Ver indicadores' }));

    expect(
      await screen.findByRole('table', { name: 'Indicadores da rede de 01/10/2026 a 31/10/2026' }),
    ).toBeInTheDocument();
    expect(backend.urls).toEqual([
      '/api/v1/network/indicators',
      '/api/v1/network/indicators?from=2026-10-01&to=2026-10-31',
    ]);
  });

  it('says why a period is refused and keeps the period that was shown', async () => {
    render(<NetworkPage />);
    await screen.findByRole('table', { name: /de 01\/11\/2026 a 23\/11\/2026/ });

    fireEvent.change(screen.getByLabelText('De'), { target: { value: '2026-11-10' } });
    fireEvent.change(screen.getByLabelText('Até'), { target: { value: '2026-11-09' } });
    await userEvent.click(screen.getByRole('button', { name: 'Ver indicadores' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar os indicadores: A data de fim não pode ser anterior à data de início',
    );
    expect(
      screen.getByRole('table', { name: 'Indicadores da rede de 01/11/2026 a 23/11/2026' }),
    ).toBeInTheDocument();
  });

  it('says when the network has no franchises yet', async () => {
    useBackend([]);
    render(<NetworkPage />);

    expect(await screen.findByText('Ainda não existem franquias.')).toBeInTheDocument();
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });

  it('says when the indicators cannot be loaded', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(() =>
        Promise.resolve({
          ok: false,
          status: 500,
          json: () => Promise.resolve({ status: 500, detail: 'Erro interno' }),
        }),
      ),
    );
    render(<NetworkPage />);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar os indicadores: Erro interno',
    );
  });
});
