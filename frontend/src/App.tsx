import { startTransition } from 'react';
import { Navigate, NavLink, Route, Routes, useNavigate } from 'react-router-dom';
import { ActivatePage } from './ActivatePage';
import { CurrentUsePage } from './CurrentUsePage';
import { FleetPage } from './FleetPage';
import { HistoryPage } from './HistoryPage';
import { HubHoursPage } from './HubHoursPage';
import { FranchisesPage } from './FranchisesPage';
import { HubList } from './HubList';
import { EnterRoute } from './EnterRoute';
import { JoinPage } from './JoinPage';
import { PickUpPage } from './PickUpPage';
import { homeFor, RequireRole, ROUTE_ROLES, SessionProvider, useSession } from './SessionContext';
import type { Role } from './session';

const MENU: Record<Role, { to: string; label: string }[]> = {
  RESIDENT: [
    { to: '/', label: 'Hubs' },
    { to: '/levantar', label: 'Levantar' },
    { to: '/utilizacao', label: 'Utilização em curso' },
    { to: '/historico', label: 'Histórico' },
  ],
  MANAGER: [
    { to: '/', label: 'Hubs' },
    { to: '/gestor/horario', label: 'Horário do hub' },
  ],
  FRANCHISEE: [
    { to: '/', label: 'Hubs' },
    { to: '/gestor/horario', label: 'Horário do hub' },
    { to: '/franqueado/frota', label: 'Frota' },
  ],
  FRANCHISOR: [{ to: '/franqueador/franquias', label: 'Franquias' }],
};

function FranchiseFleet() {
  const { session } = useSession();
  const franchiseId = session?.me.franchiseId ?? null;
  if (franchiseId === null) {
    return <p role="alert">Sem permissão</p>;
  }
  return <FleetPage franchiseId={franchiseId} />;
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

function Header() {
  const { session, signOut } = useSession();
  const navigate = useNavigate();
  if (session === null) {
    return null;
  }
  const { me } = session;
  return (
    <>
      <p>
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
      <nav aria-label="Páginas">
        {MENU[me.role].map(({ to, label }, index) => (
          <span key={to}>
            {index > 0 && ' | '}
            <NavLink to={to}>{label}</NavLink>
          </span>
        ))}
      </nav>
    </>
  );
}

function HomeRedirect() {
  const { session } = useSession();
  return <Navigate to={session ? homeFor(session.me.role) : '/entrar'} replace />;
}

export default function App() {
  return (
    <SessionProvider>
      <main>
        <h1>Alocar</h1>
        <p>Veículos partilhados do condomínio</p>
        <Header />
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
            path="/gestor/horario"
            element={
              <RequireRole roles={ROUTE_ROLES['/gestor/horario']}>
                <h2>Horário do hub</h2>
                <HubHoursPage />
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
