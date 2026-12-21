import { startTransition } from 'react';
import { Navigate, NavLink, Route, Routes, useNavigate } from 'react-router-dom';
import { ActivatePage } from './ActivatePage';
import { CurrentUsePage } from './CurrentUsePage';
import { FleetPage } from './FleetPage';
import { HistoryPage } from './HistoryPage';
import { HubHoursPage } from './HubHoursPage';
import { FranchisesPage } from './FranchisesPage';
import { HubList } from './HubList';
import { IndicatorsPage } from './IndicatorsPage';
import { JoinLinkPage } from './JoinLinkPage';
import { MaintenancePage } from './MaintenancePage';
import { MapPage } from './MapPage';
import { NetworkPage } from './NetworkPage';
import { EnterRoute } from './EnterRoute';
import { JoinPage } from './JoinPage';
import { PickUpPage } from './PickUpPage';
import { ReportFaultPage } from './ReportFaultPage';
import { TariffPage } from './TariffPage';
import { homeFor, RequireRole, ROUTE_ROLES, SessionProvider, useSession } from './SessionContext';
import type { Role } from './session';

const MENU: Record<Role, { to: string; label: string }[]> = {
  RESIDENT: [
    { to: '/', label: 'Hubs' },
    { to: '/levantar', label: 'Levantar' },
    { to: '/utilizacao', label: 'Utilização em curso' },
    { to: '/historico', label: 'Histórico' },
    { to: '/avaria', label: 'Reportar avaria' },
  ],
  MANAGER: [
    { to: '/', label: 'Hubs' },
    { to: '/gestor/horario', label: 'Horário do hub' },
    { to: '/gestor/mapa', label: 'Mapa' },
    { to: '/gestor/manutencao', label: 'Manutenção' },
    { to: '/gestor/link', label: 'Link de adesão' },
  ],
  FRANCHISEE: [
    { to: '/', label: 'Hubs' },
    { to: '/gestor/horario', label: 'Horário do hub' },
    { to: '/franqueado/frota', label: 'Frota' },
    { to: '/franqueado/tarifa', label: 'Tarifa' },
    { to: '/franqueado/mapa', label: 'Mapa' },
    { to: '/franqueado/indicadores', label: 'Indicadores' },
    { to: '/franqueado/manutencao', label: 'Manutenção' },
  ],
  FRANCHISOR: [
    { to: '/franqueador/franquias', label: 'Franquias' },
    { to: '/franqueador/rede', label: 'Rede' },
    { to: '/franqueado/indicadores', label: 'Indicadores' },
  ],
};

function FranchiseFleet() {
  const { session } = useSession();
  const franchiseId = session?.me.franchiseId ?? null;
  if (franchiseId === null) {
    return <p role="alert">Sem permissão</p>;
  }
  return <FleetPage franchiseId={franchiseId} />;
}

/** US14: the tariff of the signed-in franchisee's own franchise. */
function FranchiseTariff() {
  const { session } = useSession();
  const franchiseId = session?.me.franchiseId ?? null;
  if (franchiseId === null) {
    return <p role="alert">Sem permissão</p>;
  }
  return <TariffPage franchiseId={franchiseId} />;
}

/** US08: the join link of the signed-in manager's residence. */
function ManagerJoinLink() {
  const { session } = useSession();
  const subfleetId = session?.me.subfleetId ?? null;
  if (subfleetId === null) {
    return <p role="alert">Sem permissão</p>;
  }
  return <JoinLinkPage subfleetId={subfleetId} />;
}

function ResidentCurrentUse() {
  const { session } = useSession();
  const residentId = session?.me.residentId ?? null;
  if (residentId === null) {
    return <p role="alert">Sem permissão</p>;
  }
  return <CurrentUsePage residentId={residentId} />;
}

function ResidentHistory() {
  const { session } = useSession();
  const residentId = session?.me.residentId ?? null;
  if (residentId === null) {
    return <p role="alert">Sem permissão</p>;
  }
  return <HistoryPage residentId={residentId} />;
}

/** US13: the franchisee works on the own franchise's tickets, the manager reads the own residence's (BR12). */
function Maintenance() {
  const { session } = useSession();
  const franchiseId = session?.me.franchiseId ?? null;
  const subfleetId = session?.me.subfleetId ?? null;
  if (session?.me.role === 'FRANCHISEE' && franchiseId !== null) {
    return <MaintenancePage franchiseId={franchiseId} />;
  }
  if (session?.me.role === 'MANAGER' && subfleetId !== null) {
    return <MaintenancePage subfleetId={subfleetId} />;
  }
  return <p role="alert">Sem permissão</p>;
}

/** US12: the franchisee sees the franchise, the manager the own residence (BR12). */
function LiveMap() {
  const { session } = useSession();
  const franchiseId = session?.me.franchiseId ?? null;
  const subfleetId = session?.me.subfleetId ?? null;
  if (session?.me.role === 'FRANCHISEE' && franchiseId !== null) {
    return <MapPage franchiseId={franchiseId} />;
  }
  if (session?.me.role === 'MANAGER' && subfleetId !== null) {
    return <MapPage subfleetId={subfleetId} />;
  }
  return <p role="alert">Sem permissão</p>;
}

function FranchiseIndicators() {
  const { session } = useSession();
  if (session?.me.role === 'FRANCHISOR') {
    return <IndicatorsPage />;
  }
  const franchiseId = session?.me.franchiseId ?? null;
  if (franchiseId === null) {
    return <p role="alert">Sem permissão</p>;
  }
  return <IndicatorsPage franchiseId={franchiseId} />;
}

function Header() {
  const { session, signOut } = useSession();
  const navigate = useNavigate();
  if (session === null) {
    return null;
  }
  const { me } = session;
  return (
    <>
      <p className="account">
        {me.email} · {me.scopeName}{' '}
        <button
          type="button"
          onClick={() => {
            // Leave first, with no state, so the next user is not sent to this user's page.
            // One transition, so no page renders signed out at the old location.
            startTransition(() => {
              navigate('/entrar', { replace: true, state: {} });
              signOut();
            });
          }}
        >
          Sair
        </button>
      </p>
      <nav aria-label="Páginas" className="menu">
        {MENU[me.role].map(({ to, label }) => (
          <NavLink key={to} to={to}>
            {label}
          </NavLink>
        ))}
      </nav>
    </>
  );
}

/** SCRUM-1113: the page banner, with the brand and, once signed in, the account and the menu. */
function Masthead() {
  return (
    <header className="masthead">
      <div className="masthead-inner">
        <div className="brand">
          <h1>Alocar</h1>
          <p>Veículos partilhados do condomínio</p>
        </div>
        <Header />
      </div>
    </header>
  );
}

function HomeRedirect() {
  const { session } = useSession();
  return <Navigate to={session ? homeFor(session.me.role) : '/entrar'} replace />;
}

export default function App() {
  return (
    <SessionProvider>
      <Masthead />
      <main className="page">
        <Routes>
          <Route path="/entrar" element={<EnterRoute />} />
          <Route path="/ativar" element={<ActivatePage />} />
          <Route path="/aderir" element={<JoinPage />} />
          <Route
            path="/"
            element={
              <RequireRole roles={ROUTE_ROLES['/']}>
                <h2>Hubs</h2>
                <HubList />
              </RequireRole>
            }
          />
          <Route
            path="/levantar"
            element={
              <RequireRole roles={ROUTE_ROLES['/levantar']}>
                <h2>Levantar trotinete</h2>
                <PickUpPage />
              </RequireRole>
            }
          />
          <Route
            path="/utilizacao"
            element={
              <RequireRole roles={ROUTE_ROLES['/utilizacao']}>
                <h2>Utilização em curso</h2>
                <ResidentCurrentUse />
              </RequireRole>
            }
          />
          <Route
            path="/historico"
            element={
              <RequireRole roles={ROUTE_ROLES['/historico']}>
                <h2>Histórico</h2>
                <ResidentHistory />
              </RequireRole>
            }
          />
          <Route
            path="/avaria"
            element={
              <RequireRole roles={ROUTE_ROLES['/avaria']}>
                <h2>Reportar avaria</h2>
                <ReportFaultPage />
              </RequireRole>
            }
          />
          <Route
            path="/gestor/horario"
            element={
              <RequireRole roles={ROUTE_ROLES['/gestor/horario']}>
                <h2>Horário do hub</h2>
                <HubHoursPage />
              </RequireRole>
            }
          />
          <Route
            path="/gestor/link"
            element={
              <RequireRole roles={ROUTE_ROLES['/gestor/link']}>
                <h2>Link de adesão</h2>
                <ManagerJoinLink />
              </RequireRole>
            }
          />
          <Route
            path="/franqueado/frota"
            element={
              <RequireRole roles={ROUTE_ROLES['/franqueado/frota']}>
                <h2>Frota da franquia</h2>
                <FranchiseFleet />
              </RequireRole>
            }
          />
          <Route
            path="/franqueado/tarifa"
            element={
              <RequireRole roles={ROUTE_ROLES['/franqueado/tarifa']}>
                <h2>Tarifa da franquia</h2>
                <FranchiseTariff />
              </RequireRole>
            }
          />
          <Route
            path="/franqueado/mapa"
            element={
              <RequireRole roles={ROUTE_ROLES['/franqueado/mapa']}>
                <h2>Mapa da frota</h2>
                <LiveMap />
              </RequireRole>
            }
          />
          <Route
            path="/gestor/mapa"
            element={
              <RequireRole roles={ROUTE_ROLES['/gestor/mapa']}>
                <h2>Mapa da residência</h2>
                <LiveMap />
              </RequireRole>
            }
          />
          <Route
            path="/franqueado/indicadores"
            element={
              <RequireRole roles={ROUTE_ROLES['/franqueado/indicadores']}>
                <h2>Indicadores da franquia</h2>
                <FranchiseIndicators />
              </RequireRole>
            }
          />
          <Route
            path="/franqueado/manutencao"
            element={
              <RequireRole roles={ROUTE_ROLES['/franqueado/manutencao']}>
                <h2>Tickets de manutenção</h2>
                <Maintenance />
              </RequireRole>
            }
          />
          <Route
            path="/gestor/manutencao"
            element={
              <RequireRole roles={ROUTE_ROLES['/gestor/manutencao']}>
                <h2>Tickets de manutenção</h2>
                <Maintenance />
              </RequireRole>
            }
          />
          <Route
            path="/franqueador/rede"
            element={
              <RequireRole roles={ROUTE_ROLES['/franqueador/rede']}>
                <h2>Indicadores da rede</h2>
                <NetworkPage />
              </RequireRole>
            }
          />
          <Route
            path="/franqueador/franquias"
            element={
              <RequireRole roles={ROUTE_ROLES['/franqueador/franquias']}>
                <h2>Franquias</h2>
                <FranchisesPage />
              </RequireRole>
            }
          />
          <Route path="*" element={<HomeRedirect />} />
        </Routes>
      </main>
    </SessionProvider>
  );
}
