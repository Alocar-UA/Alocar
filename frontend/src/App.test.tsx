import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App';
import { saveSession, type Role } from './session';

const fetchMock = vi.fn();

function signInAs(
  role: Role,
  email = 'conta@alocar.demo',
  scopeName = 'Aveiro',
  franchiseId: number | null = null,
) {
  saveSession({
    token: 'token-123',
    expiresAt: new Date(Date.now() + 3600_000).toISOString(),
    me: {
      accountId: 1,
      email,
      role,
      residentId: null,
      subfleetId: null,
      franchiseId,
      scopeName,
    },
  });
}

function renderAt(path: string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  );
}

function linkNames(): string[] {
  return screen.getAllByRole('link').map((link) => link.textContent ?? '');
}

describe('App', () => {
  beforeEach(() => {
    sessionStorage.clear();
    fetchMock.mockReset();
    fetchMock.mockResolvedValue({ ok: true, status: 200, json: () => Promise.resolve([]) });
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    sessionStorage.clear();
  });

  it('sends a visitor without a session to Entrar', () => {
    renderAt('/');

    expect(screen.getByRole('heading', { name: 'Entrar' })).toBeInTheDocument();
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('Ativar is reachable without a session', () => {
    renderAt('/ativar?token=abc');

    expect(screen.getByRole('heading', { name: 'Ativar conta' })).toBeInTheDocument();
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('Criar conta is reachable without a session', () => {
    renderAt('/aderir?token=abc');

    expect(screen.getByRole('heading', { name: 'Criar conta' })).toBeInTheDocument();
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('Criar conta is shown to a signed-in user too, without redirecting', () => {
    signInAs('MANAGER');
    renderAt('/aderir?token=abc');

    expect(screen.getByRole('heading', { name: 'Criar conta' })).toBeInTheDocument();
    expect(screen.getByLabelText('Nome')).toBeInTheDocument();
    expect(screen.getByRole('navigation')).toBeInTheDocument();
  });

  it('shows the resident the hubs and Levantar', async () => {
    signInAs('RESIDENT');
    renderAt('/');

    expect(screen.getByRole('heading', { name: 'Hubs' })).toBeInTheDocument();
    expect(await screen.findByText('Ainda não existem hubs registados.')).toBeInTheDocument();
    expect(linkNames()).toEqual(['Hubs', 'Levantar']);
    expect(screen.queryByRole('link', { name: 'Horário do hub' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Frota' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Franquias' })).not.toBeInTheDocument();
  });

  it('Levantar opens the pick-up page of the resident', async () => {
    signInAs('RESIDENT');
    renderAt('/');

    await userEvent.click(screen.getByRole('link', { name: 'Levantar' }));

    expect(screen.getByRole('heading', { name: 'Levantar trotinete' })).toBeInTheDocument();
    expect(await screen.findByText('A sua residência ainda não tem hubs.')).toBeInTheDocument();
  });

  it('Levantar is only for residents', () => {
    signInAs('MANAGER');
    renderAt('/levantar');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(screen.queryByRole('link', { name: 'Levantar' })).not.toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('shows the manager hubs and hub hours', async () => {
    signInAs('MANAGER');
    renderAt('/');

    expect(linkNames()).toEqual(['Hubs', 'Horário do hub']);
    await userEvent.click(screen.getByRole('link', { name: 'Horário do hub' }));
    expect(screen.getByRole('heading', { name: 'Horário do hub' })).toBeInTheDocument();
    expect(await screen.findByText('Ainda não existem hubs registados.')).toBeInTheDocument();
  });

  it('shows the franchisee hubs, hub hours and fleet', async () => {
    signInAs('FRANCHISEE', 'franqueado@alocar.demo', 'Aveiro', 1);
    renderAt('/');

    expect(linkNames()).toEqual(['Hubs', 'Horário do hub', 'Frota']);
    await userEvent.click(screen.getByRole('link', { name: 'Frota' }));
    expect(screen.getByRole('heading', { name: 'Frota da franquia' })).toBeInTheDocument();
    expect(await screen.findByText('Esta subfrota ainda não tem hubs.')).toBeInTheDocument();
    expect(fetchMock.mock.calls.map(([url]) => url)).toContain('/api/v1/franchises/1/hubs');
  });

  it('says Sem permissão to a franchisee without a franchise', () => {
    signInAs('FRANCHISEE');
    renderAt('/franqueado/frota');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('shows the franchisor only the franchises', () => {
    signInAs('FRANCHISOR');
    renderAt('/franqueador/franquias');

    expect(screen.getByRole('heading', { name: 'Franquias' })).toBeInTheDocument();
    expect(linkNames()).toEqual(['Franquias']);
  });

  it('says Sem permissão when the role does not fit the page, without calling the API', () => {
    signInAs('RESIDENT');
    renderAt('/franqueado/frota');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('sends unknown paths to the role home, or to Entrar without a session', async () => {
    renderAt('/nao-existe');
    expect(screen.getByRole('heading', { name: 'Entrar' })).toBeInTheDocument();
  });

  it('sends unknown paths of a signed-in franchisor to Franquias', () => {
    signInAs('FRANCHISOR');
    renderAt('/nao-existe');

    expect(screen.getByRole('heading', { name: 'Franquias' })).toBeInTheDocument();
  });

  it('sends a signed-in user away from Entrar to the role home', () => {
    signInAs('MANAGER');
    renderAt('/entrar');

    expect(screen.queryByRole('heading', { name: 'Entrar' })).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Hubs' })).toBeInTheDocument();
  });

  it('Sair clears the session and shows Entrar', async () => {
    signInAs('RESIDENT');
    renderAt('/');

    await userEvent.click(screen.getByRole('button', { name: 'Sair' }));

    expect(screen.getByRole('heading', { name: 'Entrar' })).toBeInTheDocument();
    expect(sessionStorage.getItem('alocar.session')).toBeNull();
    expect(screen.queryByRole('button', { name: 'Sair' })).not.toBeInTheDocument();
  });

  it('a 401 from the API sends the user to Entrar', async () => {
    signInAs('RESIDENT');
    fetchMock.mockResolvedValue({
      ok: false,
      status: 401,
      json: () => Promise.resolve({ detail: 'Sessão terminada' }),
    });
    renderAt('/');

    expect(await screen.findByRole('heading', { name: 'Entrar' })).toBeInTheDocument();
    expect(sessionStorage.getItem('alocar.session')).toBeNull();
  });

  it('shows the account email and scope', () => {
    signInAs('MANAGER', 'gestor.acacias@alocar.demo', 'Residência das Acácias');
    renderAt('/');

    expect(
      screen.getByText('gestor.acacias@alocar.demo · Residência das Acácias'),
    ).toBeInTheDocument();
  });
});
