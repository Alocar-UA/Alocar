import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { EnterRoute } from './EnterRoute';
import { SessionProvider } from './SessionContext';
import type { Me } from './session';

const fetchMock = vi.fn();

function reply(status: number, body?: unknown) {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: () => (body === undefined ? Promise.reject(new Error('no body')) : Promise.resolve(body)),
  };
}

function me(role: Me['role']): Me {
  return {
    accountId: 7,
    email: 'conta@alocar.demo',
    role,
    residentId: null,
    subfleetId: null,
    franchiseId: null,
    scopeName: 'Aveiro',
  };
}

function renderLogin(state?: object) {
  render(
    <SessionProvider>
      <MemoryRouter initialEntries={[{ pathname: '/entrar', state }]}>
        <Routes>
          <Route path="/entrar" element={<EnterRoute />} />
          <Route path="/franqueado/frota" element={<h2>Frota da franquia</h2>} />
          <Route path="/gestor/horario" element={<h2>Horário do hub</h2>} />
          <Route path="/franqueador/franquias" element={<h2>Franquias</h2>} />
          <Route path="/" element={<h2>Hubs</h2>} />
        </Routes>
      </MemoryRouter>
    </SessionProvider>,
  );
}

async function fillAndSubmit() {
  await userEvent.type(screen.getByLabelText('Email'), 'conta@alocar.demo');
  await userEvent.type(screen.getByLabelText('Password'), 'uma-password-de-teste-longa');
  await userEvent.click(screen.getByRole('button', { name: 'Entrar' }));
}

describe('LoginPage', () => {
  beforeEach(() => {
    sessionStorage.clear();
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    sessionStorage.clear();
  });

  it('signs in and goes to the franchisee home', async () => {
    fetchMock
      .mockResolvedValueOnce(
        reply(200, {
          token: 'token-123',
          expiresAt: new Date(Date.now() + 3600_000).toISOString(),
        }),
      )
      .mockResolvedValueOnce(reply(200, me('FRANCHISEE')));
    renderLogin();

    expect(screen.getByRole('heading', { name: 'Entrar' })).toBeInTheDocument();
    await fillAndSubmit();

    expect(await screen.findByRole('heading', { name: 'Frota da franquia' })).toBeInTheDocument();
    expect(fetchMock.mock.calls[0][0]).toBe('/api/v1/auth/login');
    expect(fetchMock.mock.calls[0][1].method).toBe('POST');
    expect(fetchMock.mock.calls[1][0]).toBe('/api/v1/me');
    expect(fetchMock.mock.calls[1][1].headers.Authorization).toBe('Bearer token-123');
  });

  it('shows the server message on wrong credentials', async () => {
    fetchMock.mockResolvedValueOnce(reply(401, { detail: 'Email ou password inválidos' }));
    renderLogin();

    await fillAndSubmit();

    expect(await screen.findByRole('alert')).toHaveTextContent('Email ou password inválidos');
    expect(screen.getByRole('heading', { name: 'Entrar' })).toBeInTheDocument();
  });

  it('returns to the page that asked for login', async () => {
    fetchMock
      .mockResolvedValueOnce(
        reply(200, {
          token: 'token-123',
          expiresAt: new Date(Date.now() + 3600_000).toISOString(),
        }),
      )
      .mockResolvedValueOnce(reply(200, me('MANAGER')));
    renderLogin({ from: '/gestor/horario' });

    await fillAndSubmit();

    expect(await screen.findByRole('heading', { name: 'Horário do hub' })).toBeInTheDocument();
  });

  it('ignores a requested page the new role may not open', async () => {
    fetchMock
      .mockResolvedValueOnce(
        reply(200, {
          token: 'token-123',
          expiresAt: new Date(Date.now() + 3600_000).toISOString(),
        }),
      )
      .mockResolvedValueOnce(reply(200, me('FRANCHISOR')));
    renderLogin({ from: '/franqueado/frota' });

    await fillAndSubmit();

    expect(await screen.findByRole('heading', { name: 'Franquias' })).toBeInTheDocument();
    expect(screen.queryByText('Sem permissão')).not.toBeInTheDocument();
  });

  it('shows the error and saves no session when /me fails', async () => {
    fetchMock
      .mockResolvedValueOnce(
        reply(200, {
          token: 'token-123',
          expiresAt: new Date(Date.now() + 3600_000).toISOString(),
        }),
      )
      .mockResolvedValueOnce(reply(500, { detail: 'Erro interno' }));
    renderLogin();

    await fillAndSubmit();

    expect(await screen.findByRole('alert')).toHaveTextContent('Erro interno');
    expect(sessionStorage.length).toBe(0);
    expect(screen.getByRole('heading', { name: 'Entrar' })).toBeInTheDocument();
  });

  it('uses the right autocomplete hints', () => {
    renderLogin();
    expect(screen.getByLabelText('Email')).toHaveAttribute('autocomplete', 'username');
    expect(screen.getByLabelText('Password')).toHaveAttribute('autocomplete', 'current-password');
  });

  it('tells the user the account was activated', () => {
    renderLogin({ activated: true });
    expect(screen.getByText('Conta ativada. Já pode entrar.')).toBeInTheDocument();
  });
});
