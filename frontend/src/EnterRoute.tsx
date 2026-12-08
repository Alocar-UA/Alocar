import { Navigate, useLocation } from 'react-router-dom';
import { LoginPage } from './LoginPage';
import { homeFor, ROUTE_ROLES, useSession } from './SessionContext';

/** Entrar: a signed-in user goes to the page that asked for login if the role may open it, else home. */
export function EnterRoute() {
  const { session } = useSession();
  const from = (useLocation().state as { from?: string } | null)?.from;
  if (session === null) {
    return <LoginPage />;
  }
  const { role } = session.me;
  const target = from && ROUTE_ROLES[from]?.includes(role) ? from : homeFor(role);
  return <Navigate to={target} replace />;
}
