import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ReportFaultPage } from './ReportFaultPage';
import type { Scooter } from './api';

const HUBS = [
  { id: 1, name: 'Hub Bloco A' },
  { id: 2, name: 'Hub Bloco B' },
].map((hub) => ({
  ...hub,
  block: 'A',
  capacity: 8,
  openingTime: null,
  closingTime: null,
  openDays: ['MONDAY'],
  availableScooters: 2,
}));

const SCOOTERS: Scooter[] = [
  { id: 1, code: 'TR-001', hubId: 1, status: 'AVAILABLE' },
  { id: 2, code: 'TR-002', hubId: 1, status: 'IN_USE' },
  { id: 3, code: 'TR-003', hubId: 1, status: 'MAINTENANCE' },
  { id: 4, code: 'TR-004', hubId: 1, status: 'AVAILABLE' },
];

const REPORT = {
  ticketId: 9,
  scooterId: 1,
  scooterStatus: 'MAINTENANCE',
  description: 'O travão não prende',
  reportedAt: '2026-12-21T10:00:00Z',
  deadline: '2026-12-23T10:00:00Z',
};

function reply(status: number, body: unknown) {
  return Promise.resolve({ ok: status < 400, status, json: () => Promise.resolve(body) });
}

/** Answers like the server; a test can replace one answer. */
function useServer(overrides: Record<string, () => ReturnType<typeof reply>> = {}) {
  const answers: Record<string, () => ReturnType<typeof reply>> = {
    'GET /api/v1/hubs': () => reply(200, HUBS),
    'GET /api/v1/hubs/1/scooters': () => reply(200, SCOOTERS),
    'GET /api/v1/hubs/2/scooters': () => reply(200, []),
    'POST /api/v1/scooters/1/faults': () => reply(201, REPORT),
    ...overrides,
  };
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    const key = `${init?.method ?? 'GET'} ${url}`;
    return answers[key]?.() ?? reply(404, { detail: `unexpected ${key}` });
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

async function chooseHub(name: string) {
  await screen.findByRole('option', { name });
  await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Hub' }), name);
}

const description = () => screen.getByRole('textbox', { name: 'O que se passa com a trotinete?' });
const reportButton = () => screen.getByRole('button', { name: 'Reportar avaria' });

async function describeFault(text = 'O travão não prende') {
  await chooseHub('Hub Bloco A');
  await userEvent.click(await screen.findByRole('radio', { name: 'TR-001' }));
  await userEvent.type(description(), text);
}

describe('ReportFaultPage (US07)', () => {
  beforeEach(() => {
    useServer();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('offers only the available scooters of the chosen hub', async () => {
    render(<ReportFaultPage />);
    await chooseHub('Hub Bloco A');

    await screen.findByRole('radio', { name: 'TR-001' });
    expect(
      screen.getAllByRole('radio').map((radio) => radio.closest('label')?.textContent),
    ).toEqual(['TR-001', 'TR-004']);
    expect(screen.getByText(/Se está a usar a trotinete, devolva-a primeiro/)).toBeInTheDocument();
  });

  it('sends the description, confirms it and takes the scooter off the list (BR11)', async () => {
    const fetchMock = useServer();
    render(<ReportFaultPage />);
    await describeFault();

    await userEvent.click(reportButton());

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Avaria reportada. A trotinete TR-001 está em manutenção e não pode ser levantada até ser reparada.',
    );
    const [url, init] = fetchMock.mock.calls[fetchMock.mock.calls.length - 1];
    expect(url).toBe('/api/v1/scooters/1/faults');
    expect(init?.method).toBe('POST');
    expect(JSON.parse(init!.body as string)).toEqual({ description: 'O travão não prende' });
    expect(screen.queryByRole('radio', { name: 'TR-001' })).not.toBeInTheDocument();
    expect(screen.getByRole('radio', { name: 'TR-004' })).not.toBeChecked();
    expect(description()).toHaveValue('');
  });

  it('keeps the hub until the server answers, so the list is always of the hub chosen', async () => {
    let answer: () => void = () => {};
    useServer({
      'POST /api/v1/scooters/1/faults': () =>
        new Promise((resolve) => {
          answer = () => void reply(201, REPORT).then(resolve);
        }),
    });
    render(<ReportFaultPage />);
    await describeFault();
    const hub = screen.getByRole('combobox', { name: 'Hub' });

    await userEvent.click(reportButton());

    expect(hub).toBeDisabled();
    answer();
    await screen.findByRole('status');
    expect(hub).toBeEnabled();
    expect(hub).toHaveDisplayValue('Hub Bloco A');
    expect(screen.getByRole('radio', { name: 'TR-004' })).toBeInTheDocument();
  });

  it('needs a scooter and a description that is not blank', async () => {
    render(<ReportFaultPage />);
    await chooseHub('Hub Bloco A');
    await screen.findByRole('radio', { name: 'TR-001' });
    expect(reportButton()).toBeDisabled();

    await userEvent.click(screen.getByRole('radio', { name: 'TR-001' }));
    await userEvent.type(description(), '   ');
    expect(reportButton()).toBeDisabled();

    await userEvent.type(description(), 'Pneu furado');
    expect(reportButton()).toBeEnabled();
  });

  it('takes a description of up to 500 characters', async () => {
    render(<ReportFaultPage />);
    await chooseHub('Hub Bloco A');
    await screen.findByRole('radio', { name: 'TR-001' });

    expect(description()).toHaveAttribute('maxlength', '500');
  });

  it('shows why the report was refused and keeps what was written', async () => {
    useServer({
      'POST /api/v1/scooters/1/faults': () =>
        reply(409, { detail: 'Só se reportam avarias de trotinetes disponíveis' }),
    });
    render(<ReportFaultPage />);
    await describeFault();

    await userEvent.click(reportButton());

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível reportar a avaria: Só se reportam avarias de trotinetes disponíveis',
    );
    expect(description()).toHaveValue('O travão não prende');
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });

  it('says when the hub has no scooter to report', async () => {
    render(<ReportFaultPage />);
    await chooseHub('Hub Bloco B');

    expect(await screen.findByText('Não há trotinetes disponíveis neste hub.')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Reportar avaria' })).not.toBeInTheDocument();
  });

  it('choosing another hub clears the last confirmation', async () => {
    render(<ReportFaultPage />);
    await describeFault();
    await userEvent.click(reportButton());
    await screen.findByRole('status');

    await chooseHub('Hub Bloco B');

    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });

  it('says when the residence has no hubs', async () => {
    useServer({ 'GET /api/v1/hubs': () => reply(200, []) });
    render(<ReportFaultPage />);

    expect(await screen.findByText('A sua residência ainda não tem hubs.')).toBeInTheDocument();
  });

  it.each([
    ['GET /api/v1/hubs', 'Não foi possível carregar os hubs: HTTP 500'],
    ['GET /api/v1/hubs/1/scooters', 'Não foi possível carregar as trotinetes: HTTP 500'],
  ])('shows the error when %s fails', async (request, message) => {
    useServer({ [request]: () => reply(500, {}) });
    render(<ReportFaultPage />);
    if (request !== 'GET /api/v1/hubs') {
      await chooseHub('Hub Bloco A');
    }

    expect(await screen.findByRole('alert')).toHaveTextContent(message);
  });
});
