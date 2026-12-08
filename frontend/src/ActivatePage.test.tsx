import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App';
import { saveSession } from './session';

const fetchMock = vi.fn();
const PASSWORD = 'uma-password-de-teste-longa';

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

async function fill(password: string, confirmation: string) {
  await userEvent.type(screen.getByLabelText('Password'), password);
  await userEvent.type(screen.getByLabelText('Confirmar password'), confirmation);
  await userEvent.click(screen.getByRole('button', { name: 'Ativar' }));
}

describe('ActivatePage', () => {
  beforeEach(() => {
    sessionStorage.clear();
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('activates and goes to Entrar with the confirmation', async () => {
    fetchMock.mockResolvedValue(reply(204));
    renderAt('/ativar?token=abc');

    expect(screen.getByRole('heading', { name: 'Ativar conta' })).toBeInTheDocument();
    await fill(PASSWORD, PASSWORD);

    expect(await screen.findByText('Conta ativada. Já pode entrar.')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Entrar' })).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe('/api/v1/activations');
    expect(init.method).toBe('POST');
    expect(JSON.parse(init.body)).toEqual({ token: 'abc', password: PASSWORD });
  });

  it('refuses different passwords without calling the API', async () => {
    renderAt('/ativar?token=abc');
    await fill(PASSWORD, PASSWORD + 'x');

    expect(screen.getByRole('alert')).toHaveTextContent('As passwords não coincidem');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('refuses a short password without calling the API', async () => {
    renderAt('/ativar?token=abc');
    await fill('curta', 'curta');

    expect(screen.getByRole('alert')).toHaveTextContent(
      'A password tem de ter pelo menos 15 caracteres',
    );
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('shows the server message when the link expired', async () => {
    fetchMock.mockResolvedValue(reply(410, { detail: 'O link de ativação expirou' }));
    renderAt('/ativar?token=abc');
    await fill(PASSWORD, PASSWORD);

    expect(await screen.findByRole('alert')).toHaveTextContent('O link de ativação expirou');
    expect(screen.getByRole('heading', { name: 'Ativar conta' })).toBeInTheDocument();
  });

  it('removes the token from the address bar but still activates with it', async () => {
    window.history.replaceState(null, '', '/ativar?token=abc');
    fetchMock.mockResolvedValue(reply(204));
    renderAt('/ativar?token=abc');

    expect(window.location.pathname).toBe('/ativar');
    expect(window.location.search).toBe('');
    await fill(PASSWORD, PASSWORD);

    await screen.findByText('Conta ativada. Já pode entrar.');
    expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({
      token: 'abc',
      password: PASSWORD,
    });
  });

  it('asks the password managers for a new password in both fields', () => {
    renderAt('/ativar?token=abc');

    expect(screen.getByLabelText('Password')).toHaveAttribute('autocomplete', 'new-password');
    expect(screen.getByLabelText('Confirmar password')).toHaveAttribute(
      'autocomplete',
      'new-password',
    );
  });

  it('without a token shows the invalid-link message and no form', () => {
    renderAt('/ativar');

    expect(screen.getByRole('alert')).toHaveTextContent('O link de ativação é inválido ou expirou');
    expect(screen.queryByLabelText('Password')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Ativar' })).not.toBeInTheDocument();
  });

  it('signs out the current session when opening an activation link', async () => {
    saveSession({
      token: 'token-123',
      expiresAt: new Date(Date.now() + 3600_000).toISOString(),
      me: {
        accountId: 1,
        email: 'gestor@alocar.demo',
        role: 'MANAGER',
        residentId: null,
        subfleetId: null,
        franchiseId: null,
        scopeName: 'Aveiro',
      },
    });
    fetchMock.mockResolvedValue(reply(204));
    renderAt('/ativar?token=abc');

    await waitFor(() => expect(sessionStorage.getItem('alocar.session')).toBeNull());
    expect(screen.queryByRole('button', { name: 'Sair' })).not.toBeInTheDocument();
    await fill(PASSWORD, PASSWORD);

    expect(await screen.findByText('Conta ativada. Já pode entrar.')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Entrar' })).toBeInTheDocument();
  });

  it('keeps the token for the tab so a reload can still activate', async () => {
    renderAt('/ativar?token=abc');

    expect(sessionStorage.getItem('alocar.activation')).toBe('abc');
  });

  it('uses the stored token when the address has none', async () => {
    sessionStorage.setItem('alocar.activation', 'guardado');
    fetchMock.mockResolvedValue(reply(204));
    renderAt('/ativar');

    await fill(PASSWORD, PASSWORD);

    await screen.findByText('Conta ativada. Já pode entrar.');
    expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({
      token: 'guardado',
      password: PASSWORD,
    });
  });

  it('forgets the stored token after a successful activation', async () => {
    fetchMock.mockResolvedValue(reply(204));
    renderAt('/ativar?token=abc');
    await fill(PASSWORD, PASSWORD);

    await screen.findByText('Conta ativada. Já pode entrar.');
    expect(sessionStorage.getItem('alocar.activation')).toBeNull();
  });
});
