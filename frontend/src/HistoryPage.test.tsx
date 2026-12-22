import { render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { HistoryPage } from './HistoryPage';
import type { Payment, Use } from './api';
import { saveSession } from './session';

const ACTIVE: Use = {
  id: 14,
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

function returned(
  id: number,
  scooterCode: string,
  startedAt: string,
  lateMinutes: number,
  fineCents: number | null,
): Use {
  return {
    ...ACTIVE,
    id,
    scooterCode,
    startedAt,
    durationMinutes: 30,
    amountPaidCents: 150,
    endedAt: startedAt,
    lateMinutes,
    fineCents,
    active: false,
  };
}

const USES: Use[] = [
  ACTIVE,
  returned(13, 'TR-002', '2026-12-07T09:00:00Z', 14, 280),
  returned(12, 'TR-003', '2026-07-01T08:15:00Z', 5, 0),
  returned(11, 'TR-004', '2026-07-01T07:00:00Z', 0, null),
];

const PAYMENTS: Payment[] = [
  {
    id: 22,
    useId: 13,
    scooterCode: 'TR-002',
    kind: 'FINE',
    amountCents: 280,
    status: 'DECLINED',
    createdAt: '2026-12-07T09:44:00Z',
  },
  {
    id: 21,
    useId: 14,
    scooterCode: 'TR-001',
    kind: 'USE',
    amountCents: 300,
    status: 'PAID',
    createdAt: '2026-12-08T13:30:00Z',
  },
];

function reply(status: number, body?: unknown) {
  return Promise.resolve({
    ok: status >= 200 && status < 300,
    status,
    json: () => (body === undefined ? Promise.reject(new Error('no body')) : Promise.resolve(body)),
  });
}

/** Answers like the server: the resident's uses and payments. */
function server(overrides: Record<string, () => ReturnType<typeof reply>> = {}) {
  return vi.fn((url: string, init?: RequestInit) => {
    const key = `${init?.method ?? 'GET'} ${url}`;
    if (overrides[key]) {
      return overrides[key]();
    }
    switch (key) {
      case 'GET /api/v1/residents/3/uses':
        return reply(200, USES);
      case 'GET /api/v1/residents/3/payments':
        return reply(200, PAYMENTS);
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

/** The text of each cell of each body row of the table, with plain spaces. */
function rowsOf(table: HTMLElement): string[][] {
  return within(table)
    .getAllByRole('row')
    .slice(1)
    .map((row) =>
      within(row)
        .getAllByRole('cell')
        .map((cell) => (cell.textContent ?? '').replace(/\s/g, ' ')),
    );
}

function headersOf(table: HTMLElement): string[] {
  return within(table)
    .getAllByRole('columnheader')
    .map((header) => header.textContent ?? '');
}

describe('HistoryPage', () => {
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
    vi.unstubAllGlobals();
    sessionStorage.clear();
  });

  it('lists the uses, most recent first, with start, scooter, duration, amount paid and state', async () => {
    render(<HistoryPage residentId={3} />);

    const table = await screen.findByRole('table', { name: 'Utilizações' });
    expect(headersOf(table)).toEqual(['Início', 'Trotinete', 'Duração', 'Pago', 'Estado']);
    expect(rowsOf(table)).toEqual([
      ['08/12/2026 13:30', 'TR-001', '60 min', '3,00 €', 'Em curso'],
      [
        '07/12/2026 09:00',
        'TR-002',
        '30 min',
        '1,50 €',
        'Devolvida, 14 min de atraso, coima 2,80 €',
      ],
      ['01/07/2026 09:15', 'TR-003', '30 min', '1,50 €', 'Devolvida, 5 min de atraso'],
      ['01/07/2026 08:00', 'TR-004', '30 min', '1,50 €', 'Devolvida'],
    ]);
  });

  it('does not say a scooter that lost its signal was returned (US04)', async () => {
    useServer({
      'GET /api/v1/residents/3/uses': () =>
        reply(200, [
          { ...USES[1], signalLost: true },
          { ...USES[3], signalLost: true },
        ]),
    });
    render(<HistoryPage residentId={3} />);

    const table = await screen.findByRole('table', { name: 'Utilizações' });
    expect(rowsOf(table).map((row) => row[4])).toEqual([
      'Terminada sem sinal, 14 min de atraso, coima 2,80 €',
      'Terminada sem sinal',
    ]);
  });

  it('lists the payments with date, kind, scooter, amount and state', async () => {
    render(<HistoryPage residentId={3} />);

    const table = await screen.findByRole('table', { name: 'Pagamentos' });
    expect(headersOf(table)).toEqual(['Data', 'Tipo', 'Trotinete', 'Valor', 'Estado']);
    expect(rowsOf(table)).toEqual([
      ['07/12/2026 09:44', 'Coima', 'TR-002', '2,80 €', 'Recusado'],
      ['08/12/2026 13:30', 'Utilização', 'TR-001', '3,00 €', 'Pago'],
    ]);
  });

  it('names the loss fine of a lost scooter and its refund or waiver (US12)', async () => {
    const loss = (id: number, status: Payment['status']): Payment => ({
      id,
      useId: 15,
      scooterCode: 'TR-005',
      kind: 'LOSS',
      amountCents: 30000,
      status,
      createdAt: '2026-12-09T10:00:00Z',
    });
    useServer({
      'GET /api/v1/residents/3/payments': () =>
        reply(200, [loss(31, 'REFUNDED'), loss(32, 'WAIVED'), loss(33, 'PAID')]),
    });
    render(<HistoryPage residentId={3} />);

    const table = await screen.findByRole('table', { name: 'Pagamentos' });
    expect(rowsOf(table)).toEqual([
      ['09/12/2026 10:00', 'Coima por perda', 'TR-005', '300,00 €', 'Reembolsado'],
      ['09/12/2026 10:00', 'Coima por perda', 'TR-005', '300,00 €', 'Perdoado'],
      ['09/12/2026 10:00', 'Coima por perda', 'TR-005', '300,00 €', 'Pago'],
    ]);
  });

  it('marks the column headers for screen readers', async () => {
    render(<HistoryPage residentId={3} />);

    const table = await screen.findByRole('table', { name: 'Utilizações' });
    for (const header of within(table).getAllByRole('columnheader')) {
      expect(header).toHaveAttribute('scope', 'col');
    }
  });

  it('reads the uses and the payments of the resident with the bearer token', async () => {
    render(<HistoryPage residentId={3} />);

    await screen.findByRole('table', { name: 'Pagamentos' });
    const urls = fetchMock.mock.calls.map(([url]) => url);
    expect(urls).toContain('/api/v1/residents/3/uses');
    expect(urls).toContain('/api/v1/residents/3/payments');
    for (const [, init] of fetchMock.mock.calls) {
      expect((init?.headers as Record<string, string>).Authorization).toBe('Bearer token-123');
    }
  });

  it('asks for the uses and the payments at the same time', () => {
    useServer({
      'GET /api/v1/residents/3/uses': () => new Promise(() => {}),
      'GET /api/v1/residents/3/payments': () => new Promise(() => {}),
    });
    render(<HistoryPage residentId={3} />);

    expect(screen.getByText('A carregar o histórico…')).toBeInTheDocument();
    const urls = fetchMock.mock.calls.map(([url]) => url);
    expect(urls).toContain('/api/v1/residents/3/uses');
    expect(urls).toContain('/api/v1/residents/3/payments');
  });

  it('says when there are no uses and no payments yet', async () => {
    useServer({
      'GET /api/v1/residents/3/uses': () => reply(200, []),
      'GET /api/v1/residents/3/payments': () => reply(200, []),
    });
    render(<HistoryPage residentId={3} />);

    expect(await screen.findByText('Ainda não fez nenhuma utilização.')).toBeInTheDocument();
    expect(screen.getByText('Ainda não tem pagamentos.')).toBeInTheDocument();
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Utilizações' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Pagamentos' })).toBeInTheDocument();
  });

  it('says when the uses cannot be loaded', async () => {
    useServer({ 'GET /api/v1/residents/3/uses': () => reply(500, { detail: 'Erro interno' }) });
    render(<HistoryPage residentId={3} />);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar o histórico: Erro interno',
    );
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });

  it('says when the payments cannot be loaded', async () => {
    useServer({ 'GET /api/v1/residents/3/payments': () => reply(500, { detail: 'Erro interno' }) });
    render(<HistoryPage residentId={3} />);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar o histórico: Erro interno',
    );
  });
});
