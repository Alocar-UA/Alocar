export type Role = 'RESIDENT' | 'MANAGER' | 'FRANCHISEE' | 'FRANCHISOR';

/** The signed-in account and the scope (residence, franchise) it works in. */
export interface Me {
  accountId: number;
  email: string;
  role: Role;
  residentId: number | null;
  subfleetId: number | null;
  franchiseId: number | null;
  scopeName: string;
}

export interface Session {
  token: string;
  expiresAt: string;
  me: Me;
}

const KEY = 'alocar.session';

/** The stored session, or null (forgetting the entry) when it is missing, corrupt or expired. */
export function loadSession(): Session | null {
  const raw = sessionStorage.getItem(KEY);
  if (raw === null) {
    return null;
  }
  try {
    const session = JSON.parse(raw) as Session;
    if (typeof session?.token === 'string' && Date.parse(session.expiresAt) > Date.now()) {
      return session;
    }
  } catch {
    // corrupt entry: forget it below
  }
  sessionStorage.removeItem(KEY);
  return null;
}

export function saveSession(session: Session): void {
  sessionStorage.setItem(KEY, JSON.stringify(session));
}

export function clearSession(): void {
  sessionStorage.removeItem(KEY);
}
