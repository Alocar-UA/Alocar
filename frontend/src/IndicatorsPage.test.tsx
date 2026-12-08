import { fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { IndicatorsPage } from './IndicatorsPage';
import type { SubfleetIndicators } from './api';

function subfleet(
  subfleetId: number,
  subfleetName: string,
  values: Partial<SubfleetIndicators> = {},
): SubfleetIndicators {
  return {
    subfleetId,
    subfleetName,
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

/**
 * Porto Sereno (2) comes first by city and has one residence; Vale da Ria (1) has four, one without
 * scooters; Serra Clara (3) has none. Without dates the server answers the month so far.
 */
function fakeBackend() {
  const urls: string[] = [];
  const subfleetsOf: Record<number, SubfleetIndicators[]> = {
    1: [
      subfleet(11, 'Condomínio Jardim do Rio', { scooters: 1 }),
      subfleet(12, 'Residência Nova'),
      subfleet(10, 'Residência Ria Nova', {
        scooters: 1,
        uses: 1,
        usedMinutes: 75,
        revenueCents: 300,
        finesPaidCents: 300,
        refusedForLackOfScooters: 1,
      }),
      subfleet(13, 'Residência Salinas', {
        scooters: 2,
        uses: 1,
        usedMinutes: 20,
        revenueCents: 150,
        finesOwedCents: 280,
      }),
    ],
    2: [subfleet(20, 'Residência Farol Azul', { scooters: 3, uses: 6, usedMinutes: 240 })],
    3: [],
  };

  const json = (status: number, body: unknown) =>
    Promise.resolve({ ok: status < 400, status, json: () => Promise.resolve(body) });

  const fetchMock = vi.fn((url: string) => {
    urls.push(url);
    if (url === '/api/v1/franchises') {
      return json(200, [
        { id: 2, city: 'Porto Sereno' },
        { id: 3, city: 'Serra Clara' },
        { id: 1, city: 'Vale da Ria' },
      ]);
    }
    const [path, query = ''] = url.split('?');
    const match = path.match(/^\/api\/v1\/franchises\/(\d+)\/indicators$/);
    if (match) {
      const params = new URLSearchParams(query);
      const from = params.get('from') ?? '2026-11-01';
      const to = params.get('to') ?? '2026-11-23';
      if (to < from) {
        return json(400, {
          status: 400,
          detail: 'A data de fim não pode ser anterior à data de início',
        });
      }
      const franchiseId = Number(match[1]);
      return json(200, { franchiseId, from, to, subfleets: subfleetsOf[franchiseId] });
    }
    return json(404, { status: 404, detail: `Sem rota para ${url}` });
  });

  return { fetchMock, urls };
}

let backend: ReturnType<typeof fakeBackend>;

function cellsOf(table: HTMLElement) {
  return within(table)
    .getAllByRole('row')
    .map((row) => Array.from(row.querySelectorAll('th, td')).map((cell) => cell.textContent));
}

async function renderPage() {
  render(<IndicatorsPage />);
  return screen.findByRole('table', { name: 'Indicadores de 01/11/2026 a 23/11/2026' });
}

describe('IndicatorsPage of a franchisee (US15, BR12)', () => {
  beforeEach(() => {
    backend = fakeBackend();
    vi.stubGlobal('fetch', backend.fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the own franchise without choosing one and without asking for the franchises', async () => {
    render(<IndicatorsPage franchiseId={1} />);

    expect(
      await screen.findByRole('rowheader', { name: 'Residência Ria Nova' }),
    ).toBeInTheDocument();
    expect(screen.queryByLabelText('Franquia')).not.toBeInTheDocument();
    expect(backend.urls).toEqual(['/api/v1/franchises/1/indicators']);
    expect(backend.urls).not.toContain('/api/v1/franchises');
  });

  it('keeps the period for the own franchise only', async () => {
    render(<IndicatorsPage franchiseId={2} />);
    await screen.findByRole('table', { name: 'Indicadores de 01/11/2026 a 23/11/2026' });

    fireEvent.change(screen.getByLabelText('De'), { target: { value: '2026-10-01' } });
    await userEvent.click(screen.getByRole('button', { name: 'Ver indicadores' }));

    expect(await screen.findByRole('table', { name: /a 23\/11\/2026/ })).toBeInTheDocument();
    expect(backend.urls).toContain('/api/v1/franchises/2/indicators?from=2026-10-01&to=2026-11-23');
    expect(backend.urls.every((url) => url.startsWith('/api/v1/franchises/2/indicators'))).toBe(
      true,
    );
  });
});

describe('IndicatorsPage of the franchisor (US15)', () => {
  beforeEach(() => {
    backend = fakeBackend();
    vi.stubGlobal('fetch', backend.fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('opens on the first franchise with the month so far', async () => {
    const table = await renderPage();

    expect(screen.getByLabelText('Franquia')).toHaveDisplayValue('Porto Sereno');
    expect(screen.getByLabelText('De')).toHaveValue('2026-11-01');
    expect(screen.getByLabelText('Até')).toHaveValue('2026-11-23');
    expect(backend.urls).toContain('/api/v1/franchises/2/indicators');
    expect(cellsOf(table)[1]).toEqual([
      'Residência Farol Azul',
      '3',
      '6',
      '2,0',
      '240',
      '0,00 €',
      '0,00 €',
      '0,00 €',
      '0',
    ]);
  });

  it('shows each subfleet with its uses per scooter, money in euros and the totals', async () => {
    await renderPage();

    await userEvent.selectOptions(screen.getByLabelText('Franquia'), 'Vale da Ria');

    expect(
      await screen.findByRole('rowheader', { name: 'Residência Ria Nova' }),
    ).toBeInTheDocument();
    expect(cellsOf(screen.getByRole('table'))).toEqual([
      [
        'Subfrota',
        'Trotinetes',
        'Utilizações',
        'Utilizações por trotinete',
        'Minutos de uso',
        'Receita',
        'Coimas pagas',
        'Coimas em dívida',
        'Pedidos recusados por falta de trotinetes',
      ],
      ['Condomínio Jardim do Rio', '1', '0', '0,0', '0', '0,00 €', '0,00 €', '0,00 €', '0'],
      ['Residência Nova', '0', '0', '—', '0', '0,00 €', '0,00 €', '0,00 €', '0'],
      ['Residência Ria Nova', '1', '1', '1,0', '75', '3,00 €', '3,00 €', '0,00 €', '1'],
      ['Residência Salinas', '2', '1', '0,5', '20', '1,50 €', '0,00 €', '2,80 €', '0'],
      ['Total', '4', '2', '0,5', '95', '4,50 €', '3,00 €', '2,80 €', '1'],
    ]);
  });

  it('asks for the chosen period and keeps it for another franchise', async () => {
    await renderPage();

    fireEvent.change(screen.getByLabelText('De'), { target: { value: '2026-10-01' } });
    fireEvent.change(screen.getByLabelText('Até'), { target: { value: '2026-10-31' } });
    await userEvent.click(screen.getByRole('button', { name: 'Ver indicadores' }));

    expect(
      await screen.findByRole('table', { name: 'Indicadores de 01/10/2026 a 31/10/2026' }),
    ).toBeInTheDocument();
    expect(backend.urls).toContain('/api/v1/franchises/2/indicators?from=2026-10-01&to=2026-10-31');

    await userEvent.selectOptions(screen.getByLabelText('Franquia'), 'Vale da Ria');

    expect(
      await screen.findByRole('rowheader', { name: 'Residência Ria Nova' }),
    ).toBeInTheDocument();
    expect(backend.urls).toContain('/api/v1/franchises/1/indicators?from=2026-10-01&to=2026-10-31');
  });

  it('without a first day the server starts the period on the first day of the month', async () => {
    await renderPage();

    fireEvent.change(screen.getByLabelText('De'), { target: { value: '' } });
    fireEvent.change(screen.getByLabelText('Até'), { target: { value: '2026-11-10' } });
    await userEvent.click(screen.getByRole('button', { name: 'Ver indicadores' }));

    expect(
      await screen.findByRole('table', { name: 'Indicadores de 01/11/2026 a 10/11/2026' }),
    ).toBeInTheDocument();
    expect(backend.urls).toContain('/api/v1/franchises/2/indicators?to=2026-11-10');
    expect(screen.getByLabelText('De')).toHaveValue('2026-11-01');
  });

  it('shows why the period was refused', async () => {
    await renderPage();

    fireEvent.change(screen.getByLabelText('De'), { target: { value: '2026-11-10' } });
    fireEvent.change(screen.getByLabelText('Até'), { target: { value: '2026-11-09' } });
    await userEvent.click(screen.getByRole('button', { name: 'Ver indicadores' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar os indicadores: A data de fim não pode ser anterior à data de início',
    );
  });

  it('tells when the franchise has no subfleets yet', async () => {
    await renderPage();

    await userEvent.selectOptions(screen.getByLabelText('Franquia'), 'Serra Clara');

    expect(await screen.findByText('Esta franquia ainda não tem subfrotas.')).toBeInTheDocument();
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });

  it('tells when there are no franchises', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({ ok: true, json: () => Promise.resolve([]) }),
    );

    render(<IndicatorsPage />);

    expect(await screen.findByText('Ainda não existem franquias.')).toBeInTheDocument();
  });

  it('shows why the franchises could not be loaded', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValue({ ok: false, status: 503, json: () => Promise.reject(new Error()) }),
    );

    render(<IndicatorsPage />);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar as franquias: HTTP 503',
    );
  });
});
