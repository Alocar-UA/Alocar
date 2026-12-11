import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { TariffPage } from './TariffPage';

const fetchMock = vi.fn();

function reply(status: number, body?: unknown) {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: () => (body === undefined ? Promise.reject(new Error('no body')) : Promise.resolve(body)),
  };
}

function tariff(ratePerMinuteCents: number, finePerLateMinuteCents: number) {
  return { franchiseId: 3, ratePerMinuteCents, finePerLateMinuteCents };
}

/** The franchise starts with the network tariff: 5 cents a minute, 20 cents a late minute. */
function serverWith(put: (body: unknown) => ReturnType<typeof reply>) {
  fetchMock.mockImplementation((_url: string, init?: RequestInit) => {
    if (init?.method === 'PUT') {
      return Promise.resolve(put(JSON.parse(init.body as string)));
    }
    return Promise.resolve(reply(200, tariff(5, 20)));
  });
}

async function fillAndSave(rate: string, fine: string) {
  const user = userEvent.setup();
  for (const [label, value] of [
    ['Tarifa por minuto (cêntimos)', rate],
    ['Coima por minuto de atraso (cêntimos)', fine],
  ]) {
    await user.clear(screen.getByLabelText(label));
    if (value !== '') {
      await user.type(screen.getByLabelText(label), value);
    }
  }
  await user.click(screen.getByRole('button', { name: 'Guardar tarifa' }));
}

function puts() {
  return fetchMock.mock.calls.filter(([, init]) => init?.method === 'PUT');
}

describe('TariffPage (US14)', () => {
  beforeEach(() => {
    sessionStorage.clear();
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the current tariff and late fine of the franchise', async () => {
    serverWith(() => reply(500));
    render(<TariffPage franchiseId={3} />);

    expect(await screen.findByLabelText('Tarifa por minuto (cêntimos)')).toHaveValue(5);
    expect(screen.getByLabelText('Coima por minuto de atraso (cêntimos)')).toHaveValue(20);
    expect(
      screen.getByText(
        'Em vigor: 0,05 € por minuto; coima de 0,20 € por minuto a partir de 10 min de atraso.',
      ),
    ).toBeInTheDocument();
    expect(fetchMock.mock.calls[0][0]).toBe('/api/v1/franchises/3/tariff');
  });

  it('saves the new tariff and late fine in cents and confirms them in euros', async () => {
    serverWith((body) => reply(200, { franchiseId: 3, ...(body as object) }));
    render(<TariffPage franchiseId={3} />);
    await screen.findByLabelText('Tarifa por minuto (cêntimos)');

    await fillAndSave('10', '30');

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Tarifa guardada: 0,10 € por minuto; coima de 0,30 € por minuto de atraso. As utilizações já começadas mantêm a tarifa que tinham.',
    );
    expect(puts()).toHaveLength(1);
    expect(puts()[0][0]).toBe('/api/v1/franchises/3/tariff');
    expect(JSON.parse(puts()[0][1].body)).toEqual({
      ratePerMinuteCents: 10,
      finePerLateMinuteCents: 30,
    });
    expect(
      screen.getByText(
        'Em vigor: 0,10 € por minuto; coima de 0,30 € por minuto a partir de 10 min de atraso.',
      ),
    ).toBeInTheDocument();
  });

  it('accepts zero, a free use or no late fine', async () => {
    serverWith((body) => reply(200, { franchiseId: 3, ...(body as object) }));
    render(<TariffPage franchiseId={3} />);
    await screen.findByLabelText('Tarifa por minuto (cêntimos)');

    await fillAndSave('0', '0');

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Tarifa guardada: 0,00 € por minuto; coima de 0,00 € por minuto de atraso.',
    );
  });

  it.each([
    ['a negative rate', '-1', '20'],
    ['a fraction of a cent', '2.5', '20'],
    ['more than 100 €', '10001', '20'],
    ['an empty fine', '5', ''],
  ])('refuses %s without asking the server', async (_case, rate, fine) => {
    serverWith(() => reply(200, tariff(5, 20)));
    render(<TariffPage franchiseId={3} />);
    await screen.findByLabelText('Tarifa por minuto (cêntimos)');

    await fillAndSave(rate, fine);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível guardar a tarifa: indique um número inteiro de cêntimos entre 0 e 10000 (100 €).',
    );
    expect(puts()).toHaveLength(0);
  });

  it('accepts the highest value, 10000 cents', async () => {
    serverWith((body) => reply(200, { franchiseId: 3, ...(body as object) }));
    render(<TariffPage franchiseId={3} />);
    await screen.findByLabelText('Tarifa por minuto (cêntimos)');

    await fillAndSave('10000', '10000');

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Tarifa guardada: 100,00 € por minuto; coima de 100,00 € por minuto de atraso.',
    );
  });

  it('says why the server refused the tariff and keeps the one in force', async () => {
    serverWith(() => reply(404, { detail: 'Franchise 3 not found' }));
    render(<TariffPage franchiseId={3} />);
    await screen.findByLabelText('Tarifa por minuto (cêntimos)');

    await fillAndSave('10', '30');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível guardar a tarifa: Franchise 3 not found',
    );
    expect(
      screen.getByText(
        'Em vigor: 0,05 € por minuto; coima de 0,20 € por minuto a partir de 10 min de atraso.',
      ),
    ).toBeInTheDocument();
  });

  it('says when the tariff cannot be loaded', async () => {
    fetchMock.mockResolvedValue(reply(500));
    render(<TariffPage franchiseId={3} />);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar a tarifa:',
    );
    expect(screen.queryByRole('button', { name: 'Guardar tarifa' })).not.toBeInTheDocument();
  });
});
