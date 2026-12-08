import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App';
import { saveSession } from './session';

const fetchMock = vi.fn();
const PASSWORD = 'uma-password-de-teste-longa';
const CREATED = {
  id: 40,
  name: 'Marta Lopes',
  email: 'marta.lopes@exemplo.pt',
  subfleetId: 7,
  subfleetName: 'Residência Ria Nova',
};

function reply(status: number, body?: unknown) {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: () => (body === undefined ? Promise.reject(new Error('no body')) : Promise.resolve(body)),
  };
}

function renderAt(path: string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  );
}

async function fill(password = PASSWORD, confirmation = password) {
  await userEvent.type(screen.getByLabelText('Nome'), 'Marta Lopes');
  await userEvent.type(screen.getByLabelText('Email'), 'marta.lopes@exemplo.pt');
  await userEvent.type(screen.getByLabelText('Password'), password);
  await userEvent.type(screen.getByLabelText('Confirmar password'), confirmation);
  await userEvent.click(screen.getByRole('button', { name: 'Criar conta' }));
}

describe('JoinPage (US01 through the link the manager shares, US08)', () => {
  beforeEach(() => {
    sessionStorage.clear();
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    sessionStorage.clear();
  });

  it('creates the account in the residence and goes to Entrar with the confirmation', async () => {
    fetchMock.mockResolvedValue(reply(201, CREATED));
    renderAt('/aderir?token=abc');

    expect(screen.getByRole('heading', { name: 'Criar conta' })).toBeInTheDocument();
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
    await fill();

    expect(
      await screen.findByText('Conta criada na Residência Ria Nova. Já pode entrar.'),
    ).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Entrar' })).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe('/api/v1/residents');
    expect(init.method).toBe('POST');
    expect(init.headers).not.toHaveProperty('Authorization');
    expect(JSON.parse(init.body)).toEqual({
      joinToken: 'abc',
      name: 'Marta Lopes',
      email: 'marta.lopes@exemplo.pt',
      password: PASSWORD,
    });
  });

  it('refuses different passwords without calling the API', async () => {
    renderAt('/aderir?token=abc');
    await fill(PASSWORD, PASSWORD + 'x');

    expect(screen.getByRole('alert')).toHaveTextContent('As passwords não coincidem');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('refuses a short password without calling the API', async () => {
    renderAt('/aderir?token=abc');
    await fill('curta');

    expect(screen.getByRole('alert')).toHaveTextContent(
      'A password tem de ter pelo menos 15 caracteres',
    );
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('shows the server message when the link was disabled', async () => {
    fetchMock.mockResolvedValue(reply(410, { detail: 'O link de adesão foi desativado' }));
    renderAt('/aderir?token=abc');
    await fill();

    expect(await screen.findByRole('alert')).toHaveTextContent('O link de adesão foi desativado');
    expect(screen.getByRole('heading', { name: 'Criar conta' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Criar conta' })).toBeEnabled();
  });

  it('shows the server message when the email already has an account', async () => {
    fetchMock.mockResolvedValue(reply(409, { detail: 'Já existe uma conta com este email' }));
    renderAt('/aderir?token=abc');
    await fill();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Já existe uma conta com este email',
    );
  });

  it('without a token shows the invalid-link message and no form', () => {
    renderAt('/aderir');

    expect(screen.getByRole('alert')).toHaveTextContent('O link de adesão é inválido');
    expect(screen.queryByLabelText('Nome')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Criar conta' })).not.toBeInTheDocument();
  });

  it('removes the token from the address bar but still creates the account with it', async () => {
    window.history.replaceState(null, '', '/aderir?token=abc');
    fetchMock.mockResolvedValue(reply(201, CREATED));
    renderAt('/aderir?token=abc');

    expect(window.location.pathname).toBe('/aderir');
    expect(window.location.search).toBe('');
    await fill();

    await screen.findByText('Conta criada na Residência Ria Nova. Já pode entrar.');
    expect(JSON.parse(fetchMock.mock.calls[0][1].body).joinToken).toBe('abc');
  });

  it('keeps the token for the tab so a reload can still create the account', async () => {
    sessionStorage.setItem('alocar.join', 'guardado');
    fetchMock.mockResolvedValue(reply(201, CREATED));
    renderAt('/aderir');

    await fill();

    await screen.findByText('Conta criada na Residência Ria Nova. Já pode entrar.');
    expect(JSON.parse(fetchMock.mock.calls[0][1].body).joinToken).toBe('guardado');
    expect(sessionStorage.getItem('alocar.join')).toBeNull();
  });

  it('asks for a name, an email and a new password', () => {
    renderAt('/aderir?token=abc');

    expect(sessionStorage.getItem('alocar.join')).toBe('abc');
    expect(screen.getByLabelText('Nome')).toHaveAttribute('autocomplete', 'name');
    expect(screen.getByLabelText('Email')).toHaveAttribute('autocomplete', 'email');
    expect(screen.getByLabelText('Password')).toHaveAttribute('autocomplete', 'new-password');
    expect(screen.getByLabelText('Confirmar password')).toHaveAttribute(
      'autocomplete',
      'new-password',
    );
  });

  it('signs out the current session when opening a join link', async () => {
    saveSession({
      token: 'token-123',
      expiresAt: new Date(Date.now() + 3600_000).toISOString(),
      me: {
        accountId: 1,
        email: 'gestor@alocar.demo',
        role: 'MANAGER',
        residentId: null,
        subfleetId: 7,
        franchiseId: null,
        scopeName: 'Residência Ria Nova',
      },
    });
    renderAt('/aderir?token=abc');

    await waitFor(() => expect(sessionStorage.getItem('alocar.session')).toBeNull());
    expect(screen.queryByRole('button', { name: 'Sair' })).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Criar conta' })).toBeInTheDocument();
  });
});
