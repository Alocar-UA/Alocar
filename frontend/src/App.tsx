import { NavLink, Route, Routes, useNavigate } from 'react-router-dom';
import { ActivatePage } from './ActivatePage';
import { FleetPage } from './FleetPage';
import { HubHoursPage } from './HubHoursPage';
import { FranchisesPage } from './FranchisesPage';
import { HubList } from './HubList';
import { LoginPage } from './LoginPage';
import { RequireRole, SessionProvider, useSession } from './SessionContext';
import type { Role } from './session';

const MENU: Record<Role, { to: string; label: string }[]> = {
  RESIDENT: [{ to: '/', label: 'Hubs' }],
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
            signOut();
            navigate('/entrar');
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

export default function App() {
  return (
    <SessionProvider>
      <main>
        <h1>Alocar</h1>
        <p>Veículos partilhados do condomínio</p>
        <Header />
        <Routes>
          <Route path="/entrar" element={<LoginPage />} />
          <Route path="/ativar" element={<ActivatePage />} />
          <Route
            path="/"
            element={
              <RequireRole roles={['RESIDENT', 'MANAGER', 'FRANCHISEE']}>
                <h2>Hubs</h2>
                <HubList />
              </RequireRole>
            }
          />
          <Route
            path="/gestor/horario"
            element={
              <RequireRole roles={['MANAGER', 'FRANCHISEE']}>
                <h2>Horário do hub</h2>
                <HubHoursPage />
              </RequireRole>
            }
          />
          <Route
            path="/franqueado/frota"
            element={
              <RequireRole roles={['FRANCHISEE']}>
                <h2>Frota da franquia</h2>
                <FranchiseFleet />
              </RequireRole>
            }
          />
          <Route
            path="/franqueador/franquias"
            element={
              <RequireRole roles={['FRANCHISOR']}>
                <h2>Franquias</h2>
                <FranchisesPage />
              </RequireRole>
            }
          />
        </Routes>
      </main>
    </SessionProvider>
  );
}
