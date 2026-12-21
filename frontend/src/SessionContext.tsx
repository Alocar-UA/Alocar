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
  '/levantar': ['RESIDENT'],
  '/utilizacao': ['RESIDENT'],
  '/historico': ['RESIDENT'],
  '/avaria': ['RESIDENT'],
  '/gestor/horario': ['MANAGER', 'FRANCHISEE'],
  '/gestor/link': ['MANAGER'],
  '/gestor/manutencao': ['MANAGER'],
  '/gestor/mapa': ['MANAGER'],
  '/franqueado/mapa': ['FRANCHISEE'],
  '/franqueado/frota': ['FRANCHISEE'],
  '/franqueado/tarifa': ['FRANCHISEE'],
  '/franqueado/indicadores': ['FRANCHISEE', 'FRANCHISOR'],
  '/franqueado/manutencao': ['FRANCHISEE'],
  '/franqueador/franquias': ['FRANCHISOR'],
  '/franqueador/rede': ['FRANCHISOR'],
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
