import { act, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { PickUpPage } from './PickUpPage';
import type { DayOfWeek, Hub, HubTariff, Scooter } from './api';
import { saveSession } from './session';

const EVERY_DAY: DayOfWeek[] = [
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
  'SUNDAY',
];

const HUBS: Hub[] = [
  {
    id: 1,
    name: 'Hub Bloco A',
    block: 'A',
    capacity: 8,
    openingTime: '07:00:00',
    closingTime: '23:00:00',
    openDays: EVERY_DAY,
    availableScooters: 2,
  },
  {
    id: 2,
    name: 'Hub Bloco B',
    block: 'B',
    capacity: 4,
    openingTime: null,
    closingTime: null,
    openDays: EVERY_DAY,
    availableScooters: 0,
  },
];

const TARIFF: HubTariff = {
  hubId: 1,
  ratePerMinuteCents: 5,
  finePerLateMinuteCents: 20,
  fineThresholdMinutes: 10,
  minDurationMinutes: 10,
  maxDurationMinutes: 480,
};

const SCOOTERS: Scooter[] = [
  { id: 1, code: 'TR-001', hubId: 1, status: 'AVAILABLE' },
  { id: 2, code: 'TR-002', hubId: 1, status: 'IN_USE' },
  { id: 3, code: 'TR-003', hubId: 1, status: 'MAINTENANCE' },
  { id: 4, code: 'TR-004', hubId: 1, status: 'AVAILABLE' },
];

const USE = {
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

function reply(status: number, body?: unknown) {
  return Promise.resolve({
    ok: status >= 200 && status < 300,
    status,
    json: () => (body === undefined ? Promise.reject(new Error('no body')) : Promise.resolve(body)),
  });
}

/** Answers like the server: hubs, the scooters and tariff of each hub, and the new use. */
function server(overrides: Record<string, () => ReturnType<typeof reply>> = {}) {
  return vi.fn((url: string, init?: RequestInit) => {
    const key = `${init?.method ?? 'GET'} ${url}`;
    if (overrides[key]) {
      return overrides[key]();
    }
    switch (key) {
      case 'GET /api/v1/hubs':
        return reply(200, HUBS);
      case 'GET /api/v1/hubs/1/scooters':
        return reply(200, SCOOTERS);
      case 'GET /api/v1/hubs/1/tariff':
        return reply(200, TARIFF);
      case 'GET /api/v1/hubs/2/scooters':
        return reply(200, []);
      case 'GET /api/v1/hubs/2/tariff':
        return reply(200, { ...TARIFF, hubId: 2 });
      case 'POST /api/v1/uses':
        return reply(201, USE);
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

function hubSelect() {
  return screen.getByRole('combobox', { name: 'Hub' });
}

function durationInput() {
  return screen.getByRole('spinbutton', { name: 'Duração (minutos)' });
}

async function chooseHub(name: string) {
  await screen.findByRole('option', { name });
  await userEvent.selectOptions(hubSelect(), name);
}

async function setDuration(minutes: string) {
  await userEvent.clear(durationInput());
  await userEvent.type(durationInput(), minutes);
}

/** The confirmation links to the use in progress, so the page needs a router. */
function renderPage() {
  render(<PickUpPage />, { wrapper: MemoryRouter });
}

describe('PickUpPage', () => {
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

  it('lists the hubs of the residence to choose from, with nothing chosen yet', async () => {
    renderPage();

    await chooseHub('Hub Bloco A');
    expect(screen.getByRole('option', { name: 'Hub Bloco B' })).toBeInTheDocument();
    expect(fetchMock.mock.calls[0][0]).toBe('/api/v1/hubs');
  });

  it('shows the opening hours of the chosen hub', async () => {
    renderPage();

    await chooseHub('Hub Bloco A');

    expect(await screen.findByText('Horário: aberto das 07:00 às 23:00')).toBeInTheDocument();
  });

  it('offers only the free scooters of the chosen hub', async () => {
    renderPage();

    await chooseHub('Hub Bloco A');

    const group = await screen.findByRole('group', { name: 'Trotinete' });
    const radios = within(group).getAllByRole('radio');
    expect(radios.map((radio) => radio.getAttribute('value'))).toEqual(['1', '4']);
    expect(within(group).getByRole('radio', { name: 'TR-001' })).not.toBeChecked();
    expect(within(group).queryByRole('radio', { name: 'TR-002' })).not.toBeInTheDocument();
    expect(within(group).queryByRole('radio', { name: 'TR-003' })).not.toBeInTheDocument();
  });

  it('says when the hub has no free scooters and offers nothing to pay', async () => {
    renderPage();

    await chooseHub('Hub Bloco B');

    expect(await screen.findByText('Não há trotinetes livres neste hub.')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Pagar e levantar' })).not.toBeInTheDocument();
  });

  it('after picking up, links to the use in progress (US04)', async () => {
    renderPage();
    await chooseHub('Hub Bloco A');
    await userEvent.click(await screen.findByRole('radio', { name: 'TR-001' }));

    await userEvent.click(screen.getByRole('button', { name: 'Pagar e levantar' }));

    await screen.findByRole('status');
    expect(screen.getByRole('link', { name: 'Ver utilização em curso' })).toHaveAttribute(
      'href',
      '/utilizacao',
    );
  });

  it('asks the duration within the tariff limits, starting at the minimum', async () => {
    renderPage();

    await chooseHub('Hub Bloco A');

    await screen.findByRole('group', { name: 'Trotinete' });
    expect(durationInput()).toHaveAttribute('min', '10');
    expect(durationInput()).toHaveAttribute('max', '480');
    expect(durationInput()).toHaveValue(10);
    expect(screen.getByText('Total a pagar: 0,50 €')).toBeInTheDocument();
  });

  it('shows the price before paying and updates it with the duration (BR4)', async () => {
    renderPage();
    await chooseHub('Hub Bloco A');
    await screen.findByRole('group', { name: 'Trotinete' });

    await setDuration('60');

    expect(screen.getByText('Total a pagar: 3,00 €')).toBeInTheDocument();
    expect(screen.getByText('Preço: 0,05 € por minuto')).toBeInTheDocument();
  });

  it('tells the late fine before picking up (BR8)', async () => {
    renderPage();
    await chooseHub('Hub Bloco A');

    expect(
      await screen.findByText('Coima de 0,20 € por minuto a partir de 10 min de atraso'),
    ).toBeInTheDocument();
  });

  it('a duration outside the limits shows them and cannot be paid', async () => {
    renderPage();
    await chooseHub('Hub Bloco A');
    await userEvent.click(await screen.findByRole('radio', { name: 'TR-001' }));

    await setDuration('481');

    expect(screen.getByText('A duração tem de estar entre 10 e 480 minutos.')).toBeInTheDocument();
    expect(screen.queryByText(/Total a pagar/)).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Pagar e levantar' })).toBeDisabled();
  });

  it('cannot pay before choosing a scooter', async () => {
    renderPage();
    await chooseHub('Hub Bloco A');

    await screen.findByRole('group', { name: 'Trotinete' });

    expect(screen.getByRole('button', { name: 'Pagar e levantar' })).toBeDisabled();
  });

  it('pays and picks up the scooter, then shows until when and how much (US03)', async () => {
    renderPage();
    await chooseHub('Hub Bloco A');
    await userEvent.click(await screen.findByRole('radio', { name: 'TR-001' }));
    await setDuration('60');

    await userEvent.click(screen.getByRole('button', { name: 'Pagar e levantar' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Utilização iniciada: trotinete TR-001 até 14:30. Pagou 3,00 €.',
    );
    const [url, init] = fetchMock.mock.calls.find(([, i]) => i?.method === 'POST') ?? [];
    expect(url).toBe('/api/v1/uses');
    expect(JSON.parse(init?.body as string)).toEqual({ scooterId: 1, durationMinutes: 60 });
    expect((init?.headers as Record<string, string>).Authorization).toBe('Bearer token-123');
    expect(screen.queryByRole('button', { name: 'Pagar e levantar' })).not.toBeInTheDocument();
  });

  it('shows the server refusal as it comes and lets the resident try again', async () => {
    useServer({ 'POST /api/v1/uses': () => reply(409, { detail: 'O hub está fechado' }) });
    renderPage();
    await chooseHub('Hub Bloco A');
    await userEvent.click(await screen.findByRole('radio', { name: 'TR-001' }));

    await userEvent.click(screen.getByRole('button', { name: 'Pagar e levantar' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('O hub está fechado');
    expect(screen.getByRole('button', { name: 'Pagar e levantar' })).toBeEnabled();
  });

  it('shows a declined payment as the server says it', async () => {
    useServer({ 'POST /api/v1/uses': () => reply(402, { detail: 'Pagamento recusado' }) });
    renderPage();
    await chooseHub('Hub Bloco A');
    await userEvent.click(await screen.findByRole('radio', { name: 'TR-001' }));

    await userEvent.click(screen.getByRole('button', { name: 'Pagar e levantar' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Pagamento recusado');
  });

  it('says when the hubs cannot be loaded', async () => {
    useServer({ 'GET /api/v1/hubs': () => reply(500, { detail: 'Erro interno' }) });
    renderPage();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar os hubs: Erro interno',
    );
  });

  it('says when the residence has no hubs', async () => {
    useServer({ 'GET /api/v1/hubs': () => reply(200, []) });
    renderPage();

    expect(await screen.findByText('A sua residência ainda não tem hubs.')).toBeInTheDocument();
  });

  it('says when the hub cannot be loaded', async () => {
    useServer({ 'GET /api/v1/hubs/1/tariff': () => reply(404, { detail: 'Hub 1 not found' }) });
    renderPage();

    await chooseHub('Hub Bloco A');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar o hub: Hub 1 not found',
    );
  });

  it('a late answer for a hub chosen before does not replace the hub chosen now', async () => {
    let answerHubA: () => void = () => {};
    useServer({
      'GET /api/v1/hubs/1/scooters': () =>
        new Promise((resolve) => {
          answerHubA = () => resolve(reply(200, SCOOTERS));
        }) as ReturnType<typeof reply>,
    });
    renderPage();
    await chooseHub('Hub Bloco A');
    await userEvent.selectOptions(hubSelect(), 'Hub Bloco B');
    await screen.findByText('Não há trotinetes livres neste hub.');

    await act(async () => answerHubA());

    expect(screen.getByText('Não há trotinetes livres neste hub.')).toBeInTheDocument();
    expect(screen.queryByRole('radio', { name: 'TR-001' })).not.toBeInTheDocument();
  });
});
