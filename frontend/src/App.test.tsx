import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App';
import { saveSession, type Role } from './session';

vi.mock('react-leaflet', () => import('./testing/reactLeafletMock'));

const fetchMock = vi.fn();

function signInAs(
  role: Role,
  email = 'conta@alocar.demo',
  scopeName = 'Aveiro',
  franchiseId: number | null = null,
  residentId: number | null = null,
  subfleetId: number | null = null,
) {
  saveSession({
    token: 'token-123',
    expiresAt: new Date(Date.now() + 3600_000).toISOString(),
    me: {
      accountId: 1,
      email,
      role,
      residentId,
      subfleetId,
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

  it('shows the resident the hubs, Levantar, Utilização em curso, Histórico and Reportar avaria', async () => {
    signInAs('RESIDENT');
    renderAt('/');

    expect(screen.getByRole('heading', { name: 'Hubs' })).toBeInTheDocument();
    expect(await screen.findByText('Ainda não existem hubs registados.')).toBeInTheDocument();
    expect(linkNames()).toEqual([
      'Hubs',
      'Levantar',
      'Utilização em curso',
      'Histórico',
      'Reportar avaria',
    ]);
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

  it('Utilização em curso opens the use in progress of the resident in the session', async () => {
    signInAs('RESIDENT', 'residente@exemplo.pt', 'Residente', null, 3);
    renderAt('/');

    await userEvent.click(screen.getByRole('link', { name: 'Utilização em curso' }));

    expect(screen.getByRole('heading', { name: 'Utilização em curso' })).toBeInTheDocument();
    expect(await screen.findByText('Não tem nenhuma utilização em curso.')).toBeInTheDocument();
    expect(fetchMock.mock.calls.map(([url]) => url)).toContain('/api/v1/residents/3/uses');
  });

  it('Utilização em curso without a resident in the session asks nothing', () => {
    signInAs('RESIDENT');
    renderAt('/utilizacao');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('Utilização em curso is only for residents', () => {
    signInAs('MANAGER');
    renderAt('/utilizacao');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(screen.queryByRole('link', { name: 'Utilização em curso' })).not.toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('Histórico opens the history of the resident in the session', async () => {
    signInAs('RESIDENT', 'residente@exemplo.pt', 'Residente', null, 3);
    renderAt('/');

    await userEvent.click(screen.getByRole('link', { name: 'Histórico' }));

    expect(screen.getByRole('heading', { name: 'Histórico' })).toBeInTheDocument();
    expect(await screen.findByText('Ainda não fez nenhuma utilização.')).toBeInTheDocument();
    const urls = fetchMock.mock.calls.map(([url]) => url);
    expect(urls).toContain('/api/v1/residents/3/uses');
    expect(urls).toContain('/api/v1/residents/3/payments');
  });

  it('Histórico without a resident in the session asks nothing', () => {
    signInAs('RESIDENT');
    renderAt('/historico');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('Histórico is only for residents', () => {
    signInAs('MANAGER');
    renderAt('/historico');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(screen.queryByRole('link', { name: 'Histórico' })).not.toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('Reportar avaria opens the fault report of the resident (US07)', async () => {
    signInAs('RESIDENT');
    renderAt('/');

    await userEvent.click(screen.getByRole('link', { name: 'Reportar avaria' }));

    expect(screen.getByRole('heading', { name: 'Reportar avaria' })).toBeInTheDocument();
    expect(await screen.findByText('A sua residência ainda não tem hubs.')).toBeInTheDocument();
  });

  it('Reportar avaria is only for residents (BR12)', () => {
    signInAs('FRANCHISEE', 'franqueado@alocar.demo', 'Aveiro', 1);
    renderAt('/avaria');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(screen.queryByRole('link', { name: 'Reportar avaria' })).not.toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('shows the manager hubs, hub hours, the map, maintenance and the join link', async () => {
    signInAs('MANAGER');
    renderAt('/');

    expect(linkNames()).toEqual(['Hubs', 'Horário do hub', 'Mapa', 'Manutenção', 'Link de adesão']);
    await userEvent.click(screen.getByRole('link', { name: 'Horário do hub' }));
    expect(screen.getByRole('heading', { name: 'Horário do hub' })).toBeInTheDocument();
    expect(await screen.findByText('Ainda não existem hubs registados.')).toBeInTheDocument();
  });

  it('shows the franchisee hubs, hub hours and fleet', async () => {
    signInAs('FRANCHISEE', 'franqueado@alocar.demo', 'Aveiro', 1);
    renderAt('/');

    expect(linkNames()).toEqual([
      'Hubs',
      'Horário do hub',
      'Frota',
      'Tarifa',
      'Mapa',
      'Indicadores',
      'Manutenção',
    ]);
    await userEvent.click(screen.getByRole('link', { name: 'Frota' }));
    expect(screen.getByRole('heading', { name: 'Frota da franquia' })).toBeInTheDocument();
    expect(
      await screen.findByText(/^Esta franquia ainda não tem subfrotas\. Crie a primeira/),
    ).toBeInTheDocument();
    expect(fetchMock.mock.calls.map(([url]) => url)).toContain('/api/v1/franchises/1/hubs');
  });

  it('shows the manager the join link of their residence (US08)', async () => {
    signInAs('MANAGER', 'gestor@alocar.demo', 'Residência Ria Nova', null, null, 7);
    fetchMock.mockImplementation((url: string) =>
      Promise.resolve({
        ok: true,
        status: 200,
        json: () =>
          Promise.resolve(
            url === '/api/v1/subfleets/7'
              ? {
                  id: 7,
                  franchiseId: 1,
                  name: 'Residência Ria Nova',
                  joinLinkActive: true,
                  joinToken: 'tok-7',
                }
              : [],
          ),
      }),
    );
    renderAt('/');

    await userEvent.click(screen.getByRole('link', { name: 'Link de adesão' }));

    expect(screen.getByRole('heading', { name: 'Link de adesão' })).toBeInTheDocument();
    expect(await screen.findByLabelText('Link de adesão')).toHaveValue(
      `${window.location.origin}/aderir?token=tok-7`,
    );
    expect(fetchMock.mock.calls.map(([url]) => url)).toContain('/api/v1/subfleets/7');
  });

  it('the join link page is only for managers (US08)', () => {
    signInAs('FRANCHISEE', 'franqueado@alocar.demo', 'Vale da Ria', 1);
    renderAt('/gestor/link');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(screen.queryByLabelText('Link de adesão')).not.toBeInTheDocument();
  });

  it('says Sem permissão to a manager without a residence, without calling the API', () => {
    signInAs('MANAGER');
    renderAt('/gestor/link');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("shows the franchisee's maintenance page (US13)", async () => {
    signInAs('FRANCHISEE', 'franqueado@alocar.demo', 'Aveiro', 1);
    renderAt('/');

    await userEvent.click(screen.getByRole('link', { name: 'Manutenção' }));
    expect(screen.getByRole('heading', { name: 'Tickets de manutenção' })).toBeInTheDocument();
    expect(await screen.findByText('Não há tickets de manutenção abertos.')).toBeInTheDocument();
    const urls = fetchMock.mock.calls.map(([url]) => url);
    expect(urls).toContain('/api/v1/franchises/1/maintenance-tickets');
    expect(urls).not.toContain('/api/v1/franchises');
  });

  it('shows the manager the maintenance tickets of the own residence (US13, BR12)', async () => {
    signInAs('MANAGER', 'gestor.acacias@alocar.demo', 'Residência das Acácias', null, null, 10);
    renderAt('/');

    await userEvent.click(screen.getByRole('link', { name: 'Manutenção' }));
    expect(screen.getByRole('heading', { name: 'Tickets de manutenção' })).toBeInTheDocument();
    expect(await screen.findByText('Não há tickets de manutenção abertos.')).toBeInTheDocument();
    expect(fetchMock.mock.calls.map(([url]) => url)).toContain(
      '/api/v1/subfleets/10/maintenance-tickets',
    );
  });

  it('shows the franchisee the live map of the franchise (US12)', async () => {
    signInAs('FRANCHISEE', 'franqueado@alocar.demo', 'Aveiro', 1);
    renderAt('/');

    await userEvent.click(screen.getByRole('link', { name: 'Mapa' }));
    expect(screen.getByRole('heading', { name: 'Mapa da frota' })).toBeInTheDocument();
    expect(await screen.findByTestId('map')).toBeInTheDocument();
    expect(fetchMock.mock.calls.map(([url]) => url)).toContain(
      '/api/v1/franchises/1/scooter-positions',
    );
  });

  it('shows the manager the live map of the own residence (US12, BR12)', async () => {
    signInAs('MANAGER', 'gestor.acacias@alocar.demo', 'Residência das Acácias', null, null, 10);
    renderAt('/');

    await userEvent.click(screen.getByRole('link', { name: 'Mapa' }));
    expect(screen.getByRole('heading', { name: 'Mapa da residência' })).toBeInTheDocument();
    expect(await screen.findByTestId('map')).toBeInTheDocument();
    expect(fetchMock.mock.calls.map(([url]) => url)).toContain(
      '/api/v1/subfleets/10/scooter-positions',
    );
  });

  it('says Sem permissão to a manager without a residence on the map', () => {
    signInAs('MANAGER');
    renderAt('/gestor/mapa');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('says Sem permissão to a manager without a residence on the maintenance page', () => {
    signInAs('MANAGER');
    renderAt('/gestor/manutencao');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('Tarifa opens the tariff of the own franchise (US14)', async () => {
    signInAs('FRANCHISEE', 'franqueado@alocar.demo', 'Aveiro', 1);
    fetchMock.mockImplementation((url: string) =>
      Promise.resolve({
        ok: true,
        status: 200,
        json: () =>
          Promise.resolve(
            url === '/api/v1/franchises/1/tariff'
              ? { franchiseId: 1, ratePerMinuteCents: 5, finePerLateMinuteCents: 20 }
              : [],
          ),
      }),
    );
    renderAt('/');

    await userEvent.click(screen.getByRole('link', { name: 'Tarifa' }));
    expect(screen.getByRole('heading', { name: 'Tarifa da franquia' })).toBeInTheDocument();
    expect(await screen.findByLabelText('Tarifa por minuto (cêntimos)')).toHaveValue(5);
    expect(fetchMock.mock.calls.map(([url]) => url)).toContain('/api/v1/franchises/1/tariff');
  });

  it('says Sem permissão to a franchisee without a franchise on the tariff (US14)', () => {
    signInAs('FRANCHISEE');
    renderAt('/franqueado/tarifa');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('the tariff page is only for franchisees (US14, BR12)', () => {
    signInAs('MANAGER', 'gestor@alocar.demo', 'Quinta das Acácias', 1, null, 10);
    renderAt('/franqueado/tarifa');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(fetchMock).not.toHaveBeenCalled();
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
    expect(linkNames()).toEqual(['Franquias', 'Rede', 'Indicadores']);
  });

  it('Rede compares the franchises of the network for the franchisor (US17)', async () => {
    signInAs('FRANCHISOR');
    fetchMock.mockImplementation((url: string) =>
      Promise.resolve({
        ok: true,
        status: 200,
        json: () =>
          Promise.resolve(
            url === '/api/v1/network/indicators'
              ? { from: '2026-11-01', to: '2026-11-23', franchises: [] }
              : [],
          ),
      }),
    );
    renderAt('/franqueador/franquias');

    await userEvent.click(screen.getByRole('link', { name: 'Rede' }));
    expect(screen.getByRole('heading', { name: 'Indicadores da rede' })).toBeInTheDocument();
    expect(await screen.findByText('Ainda não existem franquias.')).toBeInTheDocument();
    expect(fetchMock.mock.calls.map(([url]) => url)).toContain('/api/v1/network/indicators');
  });

  it('the network page is only for the franchisor (US17, BR12)', () => {
    signInAs('FRANCHISEE', 'franqueado@alocar.demo', 'Aveiro', 1);
    renderAt('/franqueador/rede');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('shows the franchisee the indicators of the own franchise, without choosing one', async () => {
    signInAs('FRANCHISEE', 'franqueado@alocar.demo', 'Aveiro', 1);
    fetchMock.mockResolvedValue({
      ok: true,
      status: 200,
      json: () =>
        Promise.resolve({ franchiseId: 1, from: '2026-11-01', to: '2026-11-23', subfleets: [] }),
    });
    renderAt('/franqueado/indicadores');

    expect(screen.getByRole('heading', { name: 'Indicadores da franquia' })).toBeInTheDocument();
    expect(await screen.findByText('Esta franquia ainda não tem subfrotas.')).toBeInTheDocument();
    expect(screen.queryByLabelText('Franquia')).not.toBeInTheDocument();
    const urls = fetchMock.mock.calls.map(([url]) => url);
    expect(urls).toContain('/api/v1/franchises/1/indicators');
    expect(urls).not.toContain('/api/v1/franchises');
  });

  it('lets the franchisor choose the franchise of the indicators', async () => {
    signInAs('FRANCHISOR');
    renderAt('/franqueado/indicadores');

    expect(screen.getByRole('heading', { name: 'Indicadores da franquia' })).toBeInTheDocument();
    expect(await screen.findByText('Ainda não existem franquias.')).toBeInTheDocument();
    expect(fetchMock.mock.calls.map(([url]) => url)).toContain('/api/v1/franchises');
  });

  it('says Sem permissão to a franchisee without a franchise on the indicators', () => {
    signInAs('FRANCHISEE');
    renderAt('/franqueado/indicadores');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('says Sem permissão to a manager on the indicators, without calling the API', () => {
    signInAs('MANAGER');
    renderAt('/franqueado/indicadores');

    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão');
    expect(fetchMock).not.toHaveBeenCalled();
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

  it('puts the brand, the account and the menu in the page banner, apart from the page content', () => {
    signInAs('MANAGER', 'gestor.acacias@alocar.demo', 'Residência das Acácias');
    renderAt('/');

    const banner = screen.getByRole('banner');
    expect(within(banner).getByRole('heading', { level: 1, name: 'Alocar' })).toBeInTheDocument();
    expect(
      within(banner).getByText('gestor.acacias@alocar.demo · Residência das Acácias'),
    ).toBeInTheDocument();
    expect(within(banner).getByRole('button', { name: 'Sair' })).toBeInTheDocument();
    expect(within(banner).getByRole('navigation', { name: 'Páginas' })).toBeInTheDocument();
    const content = screen.getByRole('main');
    expect(within(content).getByRole('heading', { level: 2, name: 'Hubs' })).toBeInTheDocument();
    expect(within(content).queryByRole('navigation')).not.toBeInTheDocument();
  });

  it('shows only the brand in the banner to a visitor without a session', () => {
    renderAt('/entrar');

    const banner = screen.getByRole('banner');
    expect(within(banner).getByRole('heading', { level: 1, name: 'Alocar' })).toBeInTheDocument();
    expect(within(banner).queryByRole('button', { name: 'Sair' })).not.toBeInTheDocument();
    expect(
      within(screen.getByRole('main')).getByRole('heading', { level: 2, name: 'Entrar' }),
    ).toBeInTheDocument();
  });

  describe('login and logout flows', () => {
    const PASSWORD = 'uma-password-de-teste-longa';

    function meOf(role: Role, email: string, franchiseId: number | null = null) {
      return {
        accountId: 2,
        email,
        role,
        residentId: null,
        subfleetId: null,
        franchiseId,
        scopeName: 'Aveiro',
      };
    }

    function backend(accounts: Record<string, ReturnType<typeof meOf>>) {
      fetchMock.mockImplementation((url: string, init?: RequestInit) => {
        const ok = (body: unknown) =>
          Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(body) });
        if (url === '/api/v1/auth/login') {
          const { email } = JSON.parse(init!.body as string);
          return ok({
            token: `token-${email}`,
            expiresAt: new Date(Date.now() + 3600_000).toISOString(),
          });
        }
        if (url === '/api/v1/me') {
          const auth = (init!.headers as Record<string, string>).Authorization;
          return ok(accounts[auth.replace('Bearer token-', '')]);
        }
        return ok([]);
      });
    }

    async function logIn(email: string) {
      await userEvent.type(screen.getByLabelText('Email'), email);
      await userEvent.type(screen.getByLabelText('Password'), PASSWORD);
      await userEvent.click(screen.getByRole('button', { name: 'Entrar' }));
    }

    it('after login a manager lands on the page that asked for it', async () => {
      backend({ 'gestor@alocar.demo': meOf('MANAGER', 'gestor@alocar.demo') });
      renderAt('/gestor/horario');

      expect(screen.getByRole('heading', { name: 'Entrar' })).toBeInTheDocument();
      await logIn('gestor@alocar.demo');

      expect(await screen.findByRole('heading', { name: 'Horário do hub' })).toBeInTheDocument();
    });

    it('after login a franchisor asked for the fleet lands on Franquias', async () => {
      backend({ 'dono@alocar.demo': meOf('FRANCHISOR', 'dono@alocar.demo') });
      renderAt('/franqueado/frota');

      await logIn('dono@alocar.demo');

      expect(await screen.findByRole('heading', { name: 'Franquias' })).toBeInTheDocument();
    });

    it('Sair does not send the next user to the previous page', async () => {
      backend({ 'fr@alocar.demo': meOf('FRANCHISEE', 'fr@alocar.demo', 1) });
      signInAs('MANAGER');
      renderAt('/gestor/horario');

      await userEvent.click(screen.getByRole('button', { name: 'Sair' }));
      await logIn('fr@alocar.demo');

      expect(await screen.findByRole('heading', { name: 'Frota da franquia' })).toBeInTheDocument();
    });
  });
});
