import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App';

const fetchMock = vi.fn();
const PASSWORD = 'uma-password-de-teste-longa';
const SUBFLEET = 'Residencial Quinta das Acácias';

function reply(status: number, body?: unknown) {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: () => (body === undefined ? Promise.reject(new Error('no body')) : Promise.resolve(body)),
  };
}

function created() {
  return reply(201, {
    id: 5,
    name: 'Marta Lopes',
    email: 'marta@exemplo.pt',
    subfleetId: 2,
    subfleetName: SUBFLEET,
  });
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
  await userEvent.type(screen.getByLabelText('Email'), 'marta@exemplo.pt');
  await userEvent.type(screen.getByLabelText('Password'), password);
  await userEvent.type(screen.getByLabelText('Confirmar password'), confirmation);
  await userEvent.click(screen.getByRole('button', { name: 'Criar conta' }));
}

describe('JoinPage', () => {
  beforeEach(() => {
    sessionStorage.clear();
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('without a token shows the invalid-link message and no form', () => {
    renderAt('/aderir');

    expect(screen.getByRole('heading', { name: 'Criar conta' })).toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent('Link de adesão inválido');
    expect(screen.queryByLabelText('Nome')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Criar conta' })).not.toBeInTheDocument();
  });

  it('removes the token from the address bar but still signs up with it', async () => {
    window.history.replaceState(null, '', '/aderir?token=join-abc');
    fetchMock.mockResolvedValue(created());
    renderAt('/aderir?token=join-abc');

    expect(window.location.pathname).toBe('/aderir');
    expect(window.location.search).toBe('');
    await fill();

    await screen.findByText(`Conta criada na residência ${SUBFLEET}.`);
    expect(JSON.parse(fetchMock.mock.calls[0][1].body).joinToken).toBe('join-abc');
  });

  it('keeps the token for the tab so a reload can still create the account', async () => {
    sessionStorage.setItem('alocar.join', 'guardado');
    fetchMock.mockResolvedValue(created());
    renderAt('/aderir');

    await fill();

    await screen.findByText(`Conta criada na residência ${SUBFLEET}.`);
    expect(JSON.parse(fetchMock.mock.calls[0][1].body).joinToken).toBe('guardado');
    expect(sessionStorage.getItem('alocar.join')).toBeNull();
  });

  it('creates the account without a bearer token and links to Entrar', async () => {
    fetchMock.mockResolvedValue(created());
    renderAt('/aderir?token=join-abc');
    await fill();

    expect(await screen.findByText(`Conta criada na residência ${SUBFLEET}.`)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Entrar' })).toHaveAttribute('href', '/entrar');
    expect(screen.queryByRole('button', { name: 'Criar conta' })).not.toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe('/api/v1/residents');
    expect(init.method).toBe('POST');
    expect(init.headers.Authorization).toBeUndefined();
    expect(JSON.parse(init.body)).toEqual({
      joinToken: 'join-abc',
      name: 'Marta Lopes',
      email: 'marta@exemplo.pt',
      password: PASSWORD,
    });
  });

  it('refuses a short password without calling the API', async () => {
    renderAt('/aderir?token=join-abc');
    await fill('curta');

    expect(screen.getByRole('alert')).toHaveTextContent(
      'A password tem de ter pelo menos 15 caracteres',
    );
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('refuses different passwords without calling the API', async () => {
    renderAt('/aderir?token=join-abc');
    await fill(PASSWORD, PASSWORD + 'x');

    expect(screen.getByRole('alert')).toHaveTextContent('As passwords não coincidem');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('shows the server message when the email is taken and lets the user try again', async () => {
    fetchMock.mockResolvedValue(
      reply(409, { detail: 'Já existe uma conta com este email', code: 'BR2' }),
    );
    renderAt('/aderir?token=join-abc');
    await fill();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Já existe uma conta com este email',
    );
    expect(screen.getByRole('button', { name: 'Criar conta' })).toBeEnabled();
  });

  it('shows the server message when the link does not exist', async () => {
    fetchMock.mockResolvedValue(reply(404, { detail: 'Link de adesão inválido' }));
    renderAt('/aderir?token=nope');
    await fill();

    expect(await screen.findByRole('alert')).toHaveTextContent('Link de adesão inválido');
    expect(screen.getByRole('button', { name: 'Criar conta' })).toBeEnabled();
  });

  it('shows the server message when the link was disabled', async () => {
    fetchMock.mockResolvedValue(reply(410, { detail: 'O link de adesão foi desativado' }));
    renderAt('/aderir?token=join-abc');
    await fill();

    expect(await screen.findByRole('alert')).toHaveTextContent('O link de adesão foi desativado');
  });

  it('shows the server message for a common password', async () => {
    fetchMock.mockResolvedValue(
      reply(400, { detail: 'Esta password é demasiado comum; escolha outra' }),
    );
    renderAt('/aderir?token=join-abc');
    await fill();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Esta password é demasiado comum; escolha outra',
    );
  });

  it('asks the browser for a name, an email and a new password', () => {
    renderAt('/aderir?token=join-abc');

    expect(sessionStorage.getItem('alocar.join')).toBe('join-abc');
    expect(screen.getByLabelText('Nome')).toHaveAttribute('autocomplete', 'name');
    expect(screen.getByLabelText('Email')).toHaveAttribute('type', 'email');
    expect(screen.getByLabelText('Password')).toHaveAttribute('autocomplete', 'new-password');
    expect(screen.getByLabelText('Confirmar password')).toHaveAttribute(
      'autocomplete',
      'new-password',
    );
  });
});
