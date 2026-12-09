import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  activateAccount,
  fetchHubScooters,
  fetchHubTariff,
  fetchHubs,
  fetchMe,
  fetchPayments,
  fetchUses,
  inviteManager,
  login,
  returnScooter,
  setUnauthorizedHandler,
  signUp,
  startUse,
} from './api';
import { loadSession, saveSession } from './session';

const fetchMock = vi.fn();

function reply(status: number, body?: unknown) {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: () => (body === undefined ? Promise.reject(new Error('no body')) : Promise.resolve(body)),
  };
}

function headersOfCall(index = 0): Record<string, string> {
  return (fetchMock.mock.calls[index][1]?.headers ?? {}) as Record<string, string>;
}

function startSession() {
  saveSession({
    token: 'token-123',
    expiresAt: new Date(Date.now() + 60_000).toISOString(),
    me: {
      accountId: 1,
      email: 'residente@alocar.demo',
      role: 'RESIDENT',
      residentId: 3,
      subfleetId: null,
      franchiseId: null,
      scopeName: 'Aveiro',
    },
  });
}

describe('api client', () => {
  beforeEach(() => {
    sessionStorage.clear();
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    setUnauthorizedHandler(null);
    vi.unstubAllGlobals();
  });

  it('sends the bearer token of the session', async () => {
    startSession();
    fetchMock.mockResolvedValue(reply(200, []));
    await fetchHubs();
    expect(headersOfCall().Authorization).toBe('Bearer token-123');
  });

  it('lets the token given to fetchMe win over the stored session', async () => {
    startSession();
    fetchMock.mockResolvedValue(reply(200, {}));
    await fetchMe('token-novo');
    expect(headersOfCall().Authorization).toBe('Bearer token-novo');
  });

  it('sends no Authorization header without a session', async () => {
    fetchMock.mockResolvedValue(reply(200, []));
    await fetchHubs();
    expect(headersOfCall().Authorization).toBeUndefined();
  });

  it('on 401 clears the session and calls the unauthorized handler', async () => {
    startSession();
    const handler = vi.fn();
    setUnauthorizedHandler(handler);
    fetchMock.mockResolvedValue(reply(401, { detail: 'Token inválido' }));
    await expect(fetchHubs()).rejects.toThrow('Sessão terminada');
    expect(loadSession()).toBeNull();
    expect(handler).toHaveBeenCalledTimes(1);
  });

  it('on 403 rejects with "Sem permissão"', async () => {
    startSession();
    fetchMock.mockResolvedValue(reply(403, { detail: 'Forbidden' }));
    await expect(fetchHubs()).rejects.toThrow('Sem permissão');
  });

  it('login rejects with the server detail on 401 and does not call the handler', async () => {
    const handler = vi.fn();
    setUnauthorizedHandler(handler);
    fetchMock.mockResolvedValue(reply(401, { detail: 'Email ou password inválidos' }));
    await expect(login('a@b.pt', 'uma-password-de-teste-longa')).rejects.toThrow(
      'Email ou password inválidos',
    );
    expect(handler).not.toHaveBeenCalled();
    expect(headersOfCall().Authorization).toBeUndefined();
  });

  it('activateAccount resolves on 204 and sends no Authorization header', async () => {
    startSession();
    const json = vi.fn();
    fetchMock.mockResolvedValue({ ok: true, status: 204, json });
    await expect(
      activateAccount('token-123', 'uma-password-de-teste-longa'),
    ).resolves.toBeUndefined();
    expect(headersOfCall().Authorization).toBeUndefined();
    expect(json).not.toHaveBeenCalled();
    expect(fetchMock.mock.calls[0][0]).toBe('/api/v1/activations');
    expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({
      token: 'token-123',
      password: 'uma-password-de-teste-longa',
    });
  });

  it('inviteManager posts the email to /api/v1/subfleets/7/manager', async () => {
    startSession();
    fetchMock.mockResolvedValue(reply(201, { accountId: 9 }));
    await inviteManager(7, 'gestor@alocar.demo');
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe('/api/v1/subfleets/7/manager');
    expect(init.method).toBe('POST');
    expect(JSON.parse(init.body)).toEqual({ email: 'gestor@alocar.demo' });
    expect(headersOfCall().Authorization).toBe('Bearer token-123');
  });

  it('signUp posts the join token and the account to /api/v1/residents without a bearer token', async () => {
    startSession();
    const resident = {
      id: 5,
      name: 'Marta Lopes',
      email: 'marta@exemplo.pt',
      subfleetId: 2,
      subfleetName: 'Residencial Quinta das Acácias',
    };
    fetchMock.mockResolvedValue(reply(201, resident));
    await expect(
      signUp('join-abc', 'Marta Lopes', 'marta@exemplo.pt', 'uma-password-de-teste-longa'),
    ).resolves.toEqual(resident);
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe('/api/v1/residents');
    expect(init.method).toBe('POST');
    expect(JSON.parse(init.body)).toEqual({
      joinToken: 'join-abc',
      name: 'Marta Lopes',
      email: 'marta@exemplo.pt',
      password: 'uma-password-de-teste-longa',
    });
    expect(headersOfCall().Authorization).toBeUndefined();
  });

  it('signUp rejects with the server detail and keeps the session on 404', async () => {
    startSession();
    fetchMock.mockResolvedValue(reply(404, { detail: 'Link de adesão inválido' }));
    await expect(
      signUp('nope', 'Marta Lopes', 'marta@exemplo.pt', 'uma-password-de-teste-longa'),
    ).rejects.toThrow('Link de adesão inválido');
    expect(loadSession()).not.toBeNull();
  });

  it('fetchHubScooters and fetchHubTariff read the hub with the bearer token', async () => {
    startSession();
    fetchMock.mockResolvedValueOnce(reply(200, [])).mockResolvedValueOnce(
      reply(200, {
        hubId: 4,
        ratePerMinuteCents: 5,
        finePerLateMinuteCents: 20,
        fineThresholdMinutes: 10,
        minDurationMinutes: 10,
        maxDurationMinutes: 480,
      }),
    );
    await fetchHubScooters(4);
    await expect(fetchHubTariff(4)).resolves.toMatchObject({ hubId: 4, ratePerMinuteCents: 5 });
    expect(fetchMock.mock.calls.map(([url]) => url)).toEqual([
      '/api/v1/hubs/4/scooters',
      '/api/v1/hubs/4/tariff',
    ]);
    expect(headersOfCall(1).Authorization).toBe('Bearer token-123');
  });

  it('startUse posts the scooter and the duration to /api/v1/uses', async () => {
    startSession();
    fetchMock.mockResolvedValue(reply(201, { id: 11, scooterCode: 'TR-001' }));
    await expect(startUse(1, 60)).resolves.toMatchObject({ id: 11 });
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe('/api/v1/uses');
    expect(init.method).toBe('POST');
    expect(init.headers['Content-Type']).toBe('application/json');
    expect(JSON.parse(init.body)).toEqual({ scooterId: 1, durationMinutes: 60 });
    expect(headersOfCall().Authorization).toBe('Bearer token-123');
  });

  it('startUse rejects with the server detail of a refused rule', async () => {
    startSession();
    fetchMock.mockResolvedValue(reply(409, { detail: 'O hub está fechado' }));
    await expect(startUse(1, 60)).rejects.toThrow('O hub está fechado');
  });

  it('fetchUses reads the uses of the resident with the bearer token', async () => {
    startSession();
    fetchMock.mockResolvedValue(reply(200, [{ id: 11, active: true }]));
    await expect(fetchUses(3)).resolves.toEqual([{ id: 11, active: true }]);
    expect(fetchMock.mock.calls[0][0]).toBe('/api/v1/residents/3/uses');
    expect(headersOfCall().Authorization).toBe('Bearer token-123');
  });

  it('fetchPayments reads the payments of the resident with the bearer token', async () => {
    startSession();
    fetchMock.mockResolvedValue(reply(200, [{ id: 5, kind: 'USE', status: 'PAID' }]));
    await expect(fetchPayments(3)).resolves.toEqual([{ id: 5, kind: 'USE', status: 'PAID' }]);
    expect(fetchMock.mock.calls[0][0]).toBe('/api/v1/residents/3/payments');
    expect(headersOfCall().Authorization).toBe('Bearer token-123');
  });

  it('returnScooter posts the hub to /api/v1/uses/{id}/return', async () => {
    startSession();
    fetchMock.mockResolvedValue(reply(200, { id: 11, active: false, lateMinutes: 0 }));
    await expect(returnScooter(11, 4)).resolves.toMatchObject({ id: 11, active: false });
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe('/api/v1/uses/11/return');
    expect(init.method).toBe('POST');
    expect(init.headers['Content-Type']).toBe('application/json');
    expect(JSON.parse(init.body)).toEqual({ hubId: 4 });
    expect(headersOfCall().Authorization).toBe('Bearer token-123');
  });

  it('returnScooter rejects with the server detail of a refused rule', async () => {
    startSession();
    fetchMock.mockResolvedValue(
      reply(409, { detail: 'A trotinete tem de ser devolvida no hub onde foi levantada' }),
    );
    await expect(returnScooter(11, 5)).rejects.toThrow(
      'A trotinete tem de ser devolvida no hub onde foi levantada',
    );
  });

  it('a 401 for an older token does not clear a newer session', async () => {
    startSession();
    const handler = vi.fn();
    setUnauthorizedHandler(handler);
    fetchMock.mockImplementation(() => {
      // the user signs in again while the old request is in flight
      saveSession({
        ...JSON.parse(sessionStorage.getItem('alocar.session')!),
        token: 'token-novo',
      });
      return Promise.resolve(reply(401, { detail: 'Token inválido' }));
    });
    await expect(fetchHubs()).rejects.toThrow('Sessão terminada');
    expect(loadSession()?.token).toBe('token-novo');
    expect(handler).not.toHaveBeenCalled();
  });

  it('a 401 from /me during login is not a session end', async () => {
    const handler = vi.fn();
    setUnauthorizedHandler(handler);
    startSession();
    fetchMock.mockResolvedValue(reply(401, { detail: 'Token inválido' }));
    await expect(fetchMe('token-novo')).rejects.toThrow('Token inválido');
    expect(handler).not.toHaveBeenCalled();
    expect(loadSession()?.token).toBe('token-123');
    expect(headersOfCall().Authorization).toBe('Bearer token-novo');
  });
});
