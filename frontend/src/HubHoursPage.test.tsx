import { StrictMode } from 'react';
import { act, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { HubHoursPage } from './HubHoursPage';
import type { DayOfWeek, Hub } from './api';

const EVERY_DAY: DayOfWeek[] = [
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
  'SUNDAY',
];

const hubA: Hub = {
  id: 1,
  name: 'Hub Bloco A',
  block: 'A',
  capacity: 8,
  openingTime: '07:00:00',
  closingTime: '23:00:00',
  openDays: EVERY_DAY,
  availableScooters: 2,
};

const hubGarage: Hub = {
  id: 3,
  name: 'Hub Garagem Central',
  block: 'Garagem',
  capacity: 12,
  openingTime: null,
  closingTime: null,
  openDays: ['SATURDAY', 'SUNDAY'],
  availableScooters: 1,
};

/** GET /api/v1/hubs answers the two hubs; the PUT answers what each test gives. */
function mockApi(putResponse: Partial<Response>) {
  const fetchMock = vi.fn((_url: string, init?: RequestInit) =>
    Promise.resolve(
      init?.method === 'PUT'
        ? putResponse
        : { ok: true, json: () => Promise.resolve([hubA, hubGarage]) },
    ),
  );
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function savedBody(fetchMock: ReturnType<typeof mockApi>) {
  const put = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT');
  expect(put).toBeDefined();
  return { url: put![0], body: JSON.parse(put![1]!.body as string) };
}

async function setTime(label: string, value: string) {
  const input = screen.getByLabelText(label);
  await userEvent.clear(input);
  await userEvent.type(input, value);
}

describe('HubHoursPage (US09)', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("shows the first hub's current days and hours", async () => {
    mockApi({ ok: true });

    render(<HubHoursPage />);

    expect(await screen.findByLabelText('Hub')).toHaveValue('1');
    for (const day of ['Segunda-feira', 'Sábado', 'Domingo']) {
      expect(screen.getByLabelText(day)).toBeChecked();
    }
    expect(screen.getByLabelText('Abre às')).toHaveValue('07:00');
    expect(screen.getByLabelText('Fecha às')).toHaveValue('23:00');
    expect(screen.getByLabelText('Aberto 24 horas')).not.toBeChecked();
  });

  it('switching hub shows that hub schedule', async () => {
    mockApi({ ok: true });
    render(<HubHoursPage />);

    await userEvent.selectOptions(await screen.findByLabelText('Hub'), 'Hub Garagem Central');

    expect(screen.getByLabelText('Segunda-feira')).not.toBeChecked();
    expect(screen.getByLabelText('Sábado')).toBeChecked();
    expect(screen.getByLabelText('Aberto 24 horas')).toBeChecked();
    expect(screen.getByLabelText('Abre às')).toBeDisabled();
  });

  it('sends the chosen days and hours and confirms the new schedule', async () => {
    const saved = {
      ...hubA,
      openDays: EVERY_DAY.slice(0, 5),
      openingTime: '08:00:00',
      closingTime: '20:00:00',
    };
    const fetchMock = mockApi({ ok: true, json: () => Promise.resolve(saved) });
    render(<HubHoursPage />);
    await screen.findByLabelText('Hub');

    await userEvent.click(screen.getByLabelText('Sábado'));
    await userEvent.click(screen.getByLabelText('Domingo'));
    await setTime('Abre às', '08:00');
    await setTime('Fecha às', '20:00');
    await userEvent.click(screen.getByRole('button', { name: 'Guardar horário' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Horário guardado: aberto das 08:00 às 20:00 (seg, ter, qua, qui, sex)',
    );
    expect(savedBody(fetchMock)).toEqual({
      url: '/api/v1/hubs/1/opening-hours',
      body: {
        openDays: EVERY_DAY.slice(0, 5),
        openingTime: '08:00',
        closingTime: '20:00',
      },
    });
  });

  it('open all day on some days sends no hours', async () => {
    const saved = {
      ...hubA,
      openDays: EVERY_DAY.slice(0, 5),
      openingTime: null,
      closingTime: null,
    };
    const fetchMock = mockApi({ ok: true, json: () => Promise.resolve(saved) });
    render(<HubHoursPage />);
    await screen.findByLabelText('Hub');

    await userEvent.click(screen.getByLabelText('Sábado'));
    await userEvent.click(screen.getByLabelText('Domingo'));
    await userEvent.click(screen.getByLabelText('Aberto 24 horas'));
    expect(screen.getByLabelText('Fecha às')).toBeDisabled();
    await userEvent.click(screen.getByRole('button', { name: 'Guardar horário' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Horário guardado: aberto 24 horas (seg, ter, qua, qui, sex)',
    );
    expect(savedBody(fetchMock).body).toEqual({
      openDays: EVERY_DAY.slice(0, 5),
      openingTime: null,
      closingTime: null,
    });
  });

  it('every day open all day is always open', async () => {
    const saved = { ...hubA, openingTime: null, closingTime: null };
    const fetchMock = mockApi({ ok: true, json: () => Promise.resolve(saved) });
    render(<HubHoursPage />);
    await screen.findByLabelText('Hub');

    await userEvent.click(screen.getByLabelText('Aberto 24 horas'));
    await userEvent.click(screen.getByRole('button', { name: 'Guardar horário' }));

    expect(await screen.findByRole('status')).toHaveTextContent('Horário guardado: sempre aberto');
    expect(savedBody(fetchMock).body).toEqual({
      openDays: EVERY_DAY,
      openingTime: null,
      closingTime: null,
    });
  });

  it('does not send a schedule without hours unless it is open all day', async () => {
    const fetchMock = mockApi({ ok: true });
    render(<HubHoursPage />);
    await screen.findByLabelText('Hub');

    await userEvent.clear(screen.getByLabelText('Abre às'));
    await userEvent.clear(screen.getByLabelText('Fecha às'));
    await userEvent.click(screen.getByRole('button', { name: 'Guardar horário' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Indique a hora de abertura e a de fecho, ou marque «Aberto 24 horas».',
    );
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'PUT')).toBe(false);
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });

  it('shows why the server refused the schedule', async () => {
    mockApi({
      ok: false,
      status: 400,
      json: () =>
        Promise.resolve({
          status: 400,
          detail: 'As horas têm de ser em blocos de 15 minutos (por exemplo 07:00, 07:15, 07:30)',
        }),
    });
    render(<HubHoursPage />);
    await screen.findByLabelText('Hub');

    await setTime('Abre às', '07:10');
    await userEvent.click(screen.getByRole('button', { name: 'Guardar horário' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível guardar o horário: As horas têm de ser em blocos de 15 minutos',
    );
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });

  it('shows an error when the hubs cannot be loaded', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: false, status: 500 }));

    render(<HubHoursPage />);

    expect(await screen.findByRole('alert')).toHaveTextContent('HTTP 500');
  });

  it('a late answer to an earlier load does not reset the chosen hub', async () => {
    // Strict Mode runs the effect twice in development: the first request may answer last.
    let answerFirstLoad: (response: Partial<Response>) => void = () => {};
    const hubs = { ok: true, json: () => Promise.resolve([hubA, hubGarage]) };
    const fetchMock = vi
      .fn()
      .mockImplementationOnce(() => new Promise((resolve) => (answerFirstLoad = resolve)))
      .mockImplementation(() => Promise.resolve(hubs));
    vi.stubGlobal('fetch', fetchMock);
    render(
      <StrictMode>
        <HubHoursPage />
      </StrictMode>,
    );

    await userEvent.selectOptions(await screen.findByLabelText('Hub'), 'Hub Garagem Central');
    await act(async () => answerFirstLoad(hubs));

    expect(screen.getByLabelText('Hub')).toHaveValue('3');
  });
});
