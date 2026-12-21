import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MaintenancePage } from './MaintenancePage';
import type { MaintenanceTicket } from './api';

function ticket(
  id: number,
  scooterCode: string,
  hubName: string,
  description: string,
  deadline: string,
): MaintenanceTicket {
  return {
    id,
    scooterId: id + 100,
    scooterCode,
    scooterStatus: 'MAINTENANCE',
    hubId: 1,
    hubName,
    description,
    openedAt: '2026-11-23T08:35:00Z',
    deadline,
    closedAt: null,
  };
}

interface Call {
  method: string;
  url: string;
}

/**
 * A small in-memory backend: Vale da Ria (1) has two open tickets, one past its deadline; Porto
 * Sereno (2) has none. The residence Quinta das Acácias (10) of Vale da Ria has the first one. Tests
 * can make the next close fail with `failNextWith`.
 */
function fakeBackend() {
  const tickets = new Map<number, MaintenanceTicket[]>([
    [
      1,
      [
        ticket(7, 'TR-008', 'Hub Ria Nova', 'Travão traseiro não trava', '2020-01-01T10:00:00Z'),
        ticket(8, 'TR-011', 'Hub Jardim', 'Pneu furado', '2099-01-01T10:00:00Z'),
      ],
    ],
    [2, []],
  ]);
  const calls: Call[] = [];
  let failNext: { status: number; detail: string } | null = null;

  const json = (status: number, body: unknown) =>
    Promise.resolve({ ok: status < 400, status, json: () => Promise.resolve(body) });

  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET';
    calls.push({ method, url });
    let match: RegExpMatchArray | null;
    if (url === '/api/v1/subfleets/10/maintenance-tickets') {
      return json(200, tickets.get(1)!.slice(0, 1));
    }
    if ((match = url.match(/^\/api\/v1\/franchises\/(\d+)\/maintenance-tickets$/))) {
      return json(200, tickets.get(Number(match[1])) ?? []);
    }
    if (
      (match = url.match(/^\/api\/v1\/maintenance-tickets\/(\d+)\/close$/)) &&
      method === 'POST'
    ) {
      if (failNext) {
        const failure = failNext;
        failNext = null;
        return json(failure.status, { status: failure.status, detail: failure.detail });
      }
      const id = Number(match[1]);
      const open = tickets.get(1)!;
      const closed = open.find((t) => t.id === id)!;
      tickets.set(
        1,
        open.filter((t) => t.id !== id),
      );
      return json(200, {
        ...closed,
        scooterStatus: closed.scooterStatus === 'RETIRED' ? 'RETIRED' : 'AVAILABLE',
        closedAt: '2026-11-24T10:00:00Z',
      });
    }
    return json(404, { status: 404, detail: `Sem rota para ${method} ${url}` });
  });

  return {
    fetchMock,
    calls,
    tickets,
    failNextWith(status: number, detail: string) {
      failNext = { status, detail };
    },
  };
}

let backend: ReturnType<typeof fakeBackend>;

async function renderPage() {
  render(<MaintenancePage franchiseId={1} />);
  await screen.findByRole('row', { name: /TR-008/ });
}

describe('MaintenancePage (US13)', () => {
  beforeEach(() => {
    backend = fakeBackend();
    vi.stubGlobal('fetch', backend.fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the open tickets of the franchise with their scooter, hub, fault and deadline', async () => {
    await renderPage();

    const late = screen.getByRole('row', { name: /TR-008/ });
    expect(late).toHaveTextContent('Hub Ria Nova');
    expect(late).toHaveTextContent('Travão traseiro não trava');
    expect(late).toHaveTextContent('prazo ultrapassado');
    const onTime = screen.getByRole('row', { name: /TR-011/ });
    expect(onTime).toHaveTextContent('Pneu furado');
    expect(onTime).not.toHaveTextContent('prazo ultrapassado');
  });

  it("loads only the tickets of the franchisee's own franchise, without choosing one", async () => {
    await renderPage();

    expect(screen.queryByLabelText('Franquia')).not.toBeInTheDocument();
    expect(backend.calls).toEqual([
      { method: 'GET', url: '/api/v1/franchises/1/maintenance-tickets' },
    ]);
  });

  it('closing a ticket makes the scooter available and takes the ticket off the list', async () => {
    await renderPage();

    const row = screen.getByRole('row', { name: /TR-008/ });
    await userEvent.click(within(row).getByRole('button', { name: 'Fechar ticket' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Ticket fechado: a TR-008 está disponível',
    );
    expect(backend.calls).toContainEqual({
      method: 'POST',
      url: '/api/v1/maintenance-tickets/7/close',
    });
    expect(screen.queryByRole('row', { name: /TR-008/ })).not.toBeInTheDocument();
    expect(screen.getByRole('row', { name: /TR-011/ })).toBeInTheDocument();
  });

  it('marks the scooter that is lost and says it stays out of the fleet when its ticket closes', async () => {
    backend.tickets.get(1)![0].scooterStatus = 'RETIRED';
    await renderPage();

    const row = screen.getByRole('row', { name: /TR-008/ });
    expect(row).toHaveTextContent('TR-008 (retirada da frota)');
    expect(screen.getByRole('row', { name: /TR-011/ })).not.toHaveTextContent('retirada');
    await userEvent.click(within(row).getByRole('button', { name: 'Fechar ticket' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Ticket fechado: a TR-008 continua retirada da frota',
    );
    expect(screen.queryByRole('row', { name: /TR-008/ })).not.toBeInTheDocument();
  });

  it('shows why a ticket was not closed and keeps it on the list', async () => {
    await renderPage();
    backend.failNextWith(409, 'A trotinete não está em manutenção; o ticket não pode ser fechado');

    const row = screen.getByRole('row', { name: /TR-008/ });
    await userEvent.click(within(row).getByRole('button', { name: 'Fechar ticket' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível fechar o ticket: A trotinete não está em manutenção',
    );
    expect(screen.getByRole('row', { name: /TR-008/ })).toBeInTheDocument();
  });

  it('says when the franchise has no open tickets', async () => {
    render(<MaintenancePage franchiseId={2} />);

    expect(await screen.findByText('Não há tickets de manutenção abertos.')).toBeInTheDocument();
  });

  it('says when the tickets cannot be loaded', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({ ok: false, status: 503, json: () => Promise.reject() }),
    );

    render(<MaintenancePage franchiseId={1} />);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar os tickets: HTTP 503',
    );
  });

  it('shows the manager the open tickets of the residence, without closing them (BR12)', async () => {
    render(<MaintenancePage subfleetId={10} />);

    const row = await screen.findByRole('row', { name: /TR-008/ });
    expect(row).toHaveTextContent('Travão traseiro não trava');
    expect(screen.queryByRole('row', { name: /TR-011/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Fechar ticket' })).not.toBeInTheDocument();
    expect(backend.calls).toEqual([
      { method: 'GET', url: '/api/v1/subfleets/10/maintenance-tickets' },
    ]);
  });
});
