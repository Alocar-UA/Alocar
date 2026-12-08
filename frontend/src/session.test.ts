import { beforeEach, describe, expect, it } from 'vitest';
import { clearSession, loadSession, saveSession, type Session } from './session';

const KEY = 'alocar.session';

function sessionExpiringIn(ms: number): Session {
  return {
    token: 'token-123',
    expiresAt: new Date(Date.now() + ms).toISOString(),
    me: {
      accountId: 1,
      email: 'gestor.acacias@alocar.demo',
      role: 'MANAGER',
      residentId: null,
      subfleetId: 7,
      franchiseId: 2,
      scopeName: 'Residência das Acácias',
    },
  };
}

describe('session storage', () => {
  beforeEach(() => sessionStorage.clear());

  it('saves and loads a session', () => {
    const session = sessionExpiringIn(60_000);
    saveSession(session);
    expect(loadSession()).toEqual(session);
  });

  it('returns null and forgets an expired session', () => {
    saveSession(sessionExpiringIn(-1000));
    expect(loadSession()).toBeNull();
    expect(sessionStorage.getItem(KEY)).toBeNull();
  });

  it('returns null for a corrupt entry', () => {
    sessionStorage.setItem(KEY, '{');
    expect(loadSession()).toBeNull();
    expect(sessionStorage.getItem(KEY)).toBeNull();
  });

  it('clearSession removes it', () => {
    saveSession(sessionExpiringIn(60_000));
    clearSession();
    expect(loadSession()).toBeNull();
    expect(sessionStorage.getItem(KEY)).toBeNull();
  });
});
