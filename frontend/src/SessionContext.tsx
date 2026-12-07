/* eslint-disable react-refresh/only-export-components -- the brief keeps the hook and helpers beside the provider */
import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { setUnauthorizedHandler } from './api';
import { LoginPage } from './LoginPage';
import { clearSession, loadSession, saveSession, type Role, type Session } from './session';

interface SessionContextValue {
  session: Session | null;
  signIn(session: Session): void;
  signOut(): void;
}

const SessionContext = createContext<SessionContextValue | null>(null);

export function SessionProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session | null>(loadSession);

  useEffect(() => {
    setUnauthorizedHandler(() => setSession(null));
    return () => setUnauthorizedHandler(null);
  }, []);

  const signIn = useCallback((next: Session) => {
    saveSession(next);
    setSession(next);
  }, []);

  const signOut = useCallback(() => {
    clearSession();
    setSession(null);
  }, []);

  const value = useMemo(() => ({ session, signIn, signOut }), [session, signIn, signOut]);
  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>;
}

export function useSession(): SessionContextValue {
  const value = useContext(SessionContext);
  if (value === null) {
    throw new Error('useSession needs a SessionProvider');
  }
  return value;
}

/** The page each role lands on after signing in. */
export function homeFor(role: Role): string {
  switch (role) {
    case 'FRANCHISEE':
      return '/franqueado/frota';
    case 'FRANCHISOR':
      return '/franqueador/franquias';
    default:
      return '/';
  }
}

/** Which roles may open each protected route; shared by the router and the login redirect. */
export const ROUTE_ROLES: Record<string, Role[]> = {
  '/': ['RESIDENT', 'MANAGER', 'FRANCHISEE'],
  '/gestor/horario': ['MANAGER', 'FRANCHISEE'],
  '/franqueado/frota': ['FRANCHISEE'],
  '/franqueador/franquias': ['FRANCHISOR'],
};

/** Renders the children only for the given roles; visitors go to Entrar. */
export function RequireRole({ roles, children }: { roles: Role[]; children: ReactNode }) {
  const { session } = useSession();
  const location = useLocation();
  if (session === null) {
    return <Navigate to="/entrar" replace state={{ from: location.pathname }} />;
  }
  if (!roles.includes(session.me.role)) {
    return <p role="alert">Sem permissão</p>;
  }
  return <>{children}</>;
}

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
