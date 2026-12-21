import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { FranchisesPage } from './FranchisesPage';

const fetchMock = vi.fn();

function json(status: number, body: unknown) {
  return { ok: status < 400, status, json: () => Promise.resolve(body) };
}

async function register() {
  await userEvent.type(await screen.findByLabelText('Cidade'), 'Braga');
  await userEvent.type(screen.getByLabelText('Email do titular'), 'titular@braga.pt');
  await userEvent.click(screen.getByRole('button', { name: 'Registar' }));
}

describe('FranchisesPage', () => {
  beforeEach(() => {
    sessionStorage.clear();
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('lists the franchises', async () => {
    fetchMock.mockResolvedValue(
      json(200, [
        { id: 1, city: 'Aveiro' },
        { id: 2, city: 'Porto' },
      ]),
    );
    render(<FranchisesPage />);

    const list = await screen.findByRole('list', { name: 'Franquias' });
    expect(list).toHaveTextContent('Aveiro');
    expect(list).toHaveTextContent('Porto');
  });

  it('says when there are no franchises', async () => {
    fetchMock.mockResolvedValue(json(200, []));
    render(<FranchisesPage />);

    expect(await screen.findByText('Ainda não existem franquias.')).toBeInTheDocument();
  });

  it('registers a franchise and shows the holder activation link', async () => {
    fetchMock.mockImplementation((_url: string, init?: RequestInit) => {
      if (init?.method === 'POST') {
        return Promise.resolve(
          json(201, {
            franchiseId: 3,
            city: 'Braga',
            holderEmail: 'titular@braga.pt',
            activationToken: 'tok-2',
            activationExpiresAt: '2026-12-10T10:00:00Z',
          }),
        );
      }
      const braga = fetchMock.mock.calls.some(([, i]) => i?.method === 'POST');
      return Promise.resolve(
        json(
          200,
          braga
            ? [
                { id: 1, city: 'Aveiro' },
                { id: 3, city: 'Braga' },
              ]
            : [{ id: 1, city: 'Aveiro' }],
        ),
      );
    });
    render(<FranchisesPage />);

    await register();

    expect(await screen.findByLabelText('Link de ativação')).toHaveValue(
      `${window.location.origin}/ativar?token=tok-2`,
    );
    const list = screen.getByRole('list', { name: 'Franquias' });
    expect(await within(list).findByText('Braga')).toBeInTheDocument();
    const post = fetchMock.mock.calls.find(([, i]) => i?.method === 'POST')!;
    expect(post[0]).toBe('/api/v1/franchises');
    expect(JSON.parse(post[1].body)).toEqual({ city: 'Braga', holderEmail: 'titular@braga.pt' });
  });

  it('shows the server message when the city is taken', async () => {
    fetchMock.mockImplementation((_url: string, init?: RequestInit) =>
      Promise.resolve(
        init?.method === 'POST'
          ? json(409, { status: 409, detail: 'Já existe uma franquia nesta cidade' })
          : json(200, [{ id: 1, city: 'Braga' }]),
      ),
    );
    render(<FranchisesPage />);

    await register();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Já existe uma franquia nesta cidade',
    );
    expect(screen.queryByLabelText('Link de ativação')).not.toBeInTheDocument();
  });

  it('disables Registar while the request is pending and sends it once', async () => {
    fetchMock.mockImplementation((_url: string, init?: RequestInit) =>
      init?.method === 'POST' ? new Promise(() => {}) : Promise.resolve(json(200, [])),
    );
    render(<FranchisesPage />);
    await userEvent.type(await screen.findByLabelText('Cidade'), 'Braga');
    await userEvent.type(screen.getByLabelText('Email do titular'), 'titular@braga.pt');
    const button = screen.getByRole('button', { name: 'Registar' });

    await userEvent.dblClick(button);

    expect(button).toBeDisabled();
    expect(fetchMock.mock.calls.filter(([, i]) => i?.method === 'POST')).toHaveLength(1);
  });
});

describe('FranchisesPage, inviting the holder again (US16)', () => {
  const FRANCHISES = [
    { id: 1, city: 'Aveiro' },
    { id: 2, city: 'Porto Sereno' },
  ];

  /** The backend: the list of franchises, and one answer for each POST by its URL. */
  function backend(posts: Record<string, () => unknown>) {
    fetchMock.mockImplementation((url: string, init?: RequestInit) =>
      Promise.resolve(init?.method === 'POST' ? posts[url]() : json(200, FRANCHISES)),
    );
  }

  function invitation(email: string, activationToken: string) {
    return json(201, {
      accountId: 7,
      email,
      role: 'FRANCHISEE',
      activationToken,
      activationExpiresAt: '2026-12-22T10:00:00Z',
    });
  }

  function registration(franchiseId: number, city: string) {
    return json(201, {
      franchiseId,
      city,
      holderEmail: 'titular@braga.pt',
      activationToken: 'tok-old',
      activationExpiresAt: '2026-12-22T10:00:00Z',
    });
  }

  async function form() {
    return within(await screen.findByRole('region', { name: 'Convidar titular' }));
  }

  async function invite(city: string, email: string) {
    const section = await form();
    await userEvent.selectOptions(section.getByLabelText('Franquia'), city);
    await userEvent.type(section.getByLabelText('Email para o convite'), email);
    await userEvent.click(section.getByRole('button', { name: 'Convidar' }));
  }

  const posts = () => fetchMock.mock.calls.filter(([, i]) => i?.method === 'POST');

  beforeEach(() => {
    sessionStorage.clear();
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('gives a new activation link for the holder of the chosen franchise', async () => {
    backend({ '/api/v1/franchises/2/holder': () => invitation('novo@porto.exemplo', 'tok-9') });
    render(<FranchisesPage />);

    await invite('Porto Sereno', 'novo@porto.exemplo');

    const section = await form();
    expect(await section.findByLabelText('Link de ativação')).toHaveValue(
      `${window.location.origin}/ativar?token=tok-9`,
    );
    expect(section.getByRole('status')).toHaveTextContent('Envie este link a novo@porto.exemplo.');
    expect(section.getByLabelText('Email para o convite')).toHaveValue('');
    expect(posts()).toHaveLength(1);
    expect(JSON.parse(posts()[0][1].body)).toEqual({ email: 'novo@porto.exemplo' });
  });

  it('says when to use it and that the previous link stops working', async () => {
    backend({});
    render(<FranchisesPage />);

    const section = await form();

    expect(section.getByText(/ainda não ativou a conta/)).toHaveTextContent(
      'O link anterior deixa de funcionar.',
    );
  });

  it('has no franchise chosen at first and sends nothing until there is one', async () => {
    backend({});
    render(<FranchisesPage />);
    const section = await form();

    expect(section.getByLabelText('Franquia')).toHaveDisplayValue('Escolha uma franquia');
    await userEvent.type(section.getByLabelText('Email para o convite'), 'novo@porto.exemplo');
    await userEvent.click(section.getByRole('button', { name: 'Convidar' }));

    expect(posts()).toHaveLength(0);
  });

  it('shows the server message when the holder already has an active account', async () => {
    backend({
      '/api/v1/franchises/1/holder': () =>
        json(409, { status: 409, detail: 'A conta já foi ativada' }),
    });
    render(<FranchisesPage />);

    await invite('Aveiro', 'titular@aveiro.exemplo');

    const section = await form();
    expect(await section.findByRole('alert')).toHaveTextContent('A conta já foi ativada');
    expect(section.queryByLabelText('Link de ativação')).not.toBeInTheDocument();
    expect(section.getByLabelText('Email para o convite')).toHaveValue('titular@aveiro.exemplo');
  });

  it('takes away the link of the registration, which a new invitation may have replaced', async () => {
    backend({
      '/api/v1/franchises': () => registration(1, 'Aveiro'),
      '/api/v1/franchises/1/holder': () => invitation('titular@braga.pt', 'tok-new'),
    });
    render(<FranchisesPage />);
    await register();
    expect(await screen.findByLabelText('Link de ativação')).toHaveValue(
      `${window.location.origin}/ativar?token=tok-old`,
    );

    await invite('Aveiro', 'titular@braga.pt');

    expect(await (await form()).findByLabelText('Link de ativação')).toBeInTheDocument();
    expect(screen.getAllByLabelText('Link de ativação')).toHaveLength(1);
    expect(screen.getByLabelText('Link de ativação')).toHaveValue(
      `${window.location.origin}/ativar?token=tok-new`,
    );
  });

  it('keeps the link of the registration when the invitation is for another franchise', async () => {
    backend({
      '/api/v1/franchises': () => registration(1, 'Aveiro'),
      '/api/v1/franchises/2/holder': () => invitation('novo@porto.exemplo', 'tok-9'),
    });
    render(<FranchisesPage />);
    await register();
    await screen.findByLabelText('Link de ativação');

    await invite('Porto Sereno', 'novo@porto.exemplo');

    expect(await (await form()).findByLabelText('Link de ativação')).toHaveValue(
      `${window.location.origin}/ativar?token=tok-9`,
    );
    const registerSection = within(screen.getByRole('region', { name: 'Registar franquia' }));
    expect(registerSection.getByLabelText('Link de ativação')).toHaveValue(
      `${window.location.origin}/ativar?token=tok-old`,
    );
  });

  it('keeps the link of the last registration when the next one is refused', async () => {
    let answer = registration(3, 'Braga');
    backend({ '/api/v1/franchises': () => answer });
    render(<FranchisesPage />);
    await register();
    await screen.findByLabelText('Link de ativação');

    answer = json(409, { status: 409, detail: 'Já existe uma franquia nesta cidade' });
    await register();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Já existe uma franquia nesta cidade',
    );
    expect(screen.getByLabelText('Link de ativação')).toHaveValue(
      `${window.location.origin}/ativar?token=tok-old`,
    );
  });

  it('keeps the list and the new link when the list cannot be read again', async () => {
    let reads = 0;
    fetchMock.mockImplementation((url: string, init?: RequestInit) => {
      if (init?.method === 'POST') {
        return Promise.resolve(
          url === '/api/v1/franchises'
            ? registration(3, 'Braga')
            : invitation('novo@porto.exemplo', 'tok-9'),
        );
      }
      reads += 1;
      return Promise.resolve(reads === 1 ? json(200, FRANCHISES) : json(500, {}));
    });
    render(<FranchisesPage />);
    await invite('Porto Sereno', 'novo@porto.exemplo');
    await (await form()).findByLabelText('Link de ativação');

    await register();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar as franquias: HTTP 500',
    );
    expect(screen.getByRole('list', { name: 'Franquias' })).toHaveTextContent('Porto Sereno');
    expect((await form()).getByLabelText('Link de ativação')).toHaveValue(
      `${window.location.origin}/ativar?token=tok-9`,
    );
  });

  it('does not say there are no franchises when the first one was just registered', async () => {
    let reads = 0;
    fetchMock.mockImplementation((_url: string, init?: RequestInit) => {
      if (init?.method === 'POST') {
        return Promise.resolve(registration(3, 'Braga'));
      }
      reads += 1;
      return Promise.resolve(reads === 1 ? json(200, []) : json(500, {}));
    });
    render(<FranchisesPage />);
    await screen.findByText('Ainda não existem franquias.');

    await register();

    await screen.findByRole('alert');
    expect(screen.queryByText('Ainda não existem franquias.')).not.toBeInTheDocument();
  });

  it('is not offered while there are no franchises', async () => {
    fetchMock.mockResolvedValue(json(200, []));
    render(<FranchisesPage />);

    await screen.findByText('Ainda não existem franquias.');

    expect(screen.queryByRole('region', { name: 'Convidar titular' })).not.toBeInTheDocument();
  });
});
