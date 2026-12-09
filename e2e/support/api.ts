import type { APIRequestContext } from '@playwright/test';

export interface Api {
  get(path: string): Promise<unknown>;
  post(path: string, body: unknown): Promise<unknown>;
}

/** Signs in through the API and returns a client that sends the bearer token. */
export async function apiAs(
  request: APIRequestContext,
  email: string,
  password: string,
): Promise<Api> {
  const login = await request.post('/api/v1/auth/login', { data: { email, password } });
  if (!login.ok()) {
    throw new Error(`Sign-in as ${email} failed with status ${login.status()}`);
  }
  const { token } = (await login.json()) as { token: string };
  const headers = { Authorization: `Bearer ${token}` };

  async function parse(response: Awaited<ReturnType<APIRequestContext['get']>>, what: string) {
    if (!response.ok()) {
      throw new Error(`${what} failed with status ${response.status()}: ${await response.text()}`);
    }
    return response.json();
  }

  return {
    get: async (path) => parse(await request.get(path, { headers }), `GET ${path}`),
    post: async (path, body) =>
      parse(await request.post(path, { headers, data: body }), `POST ${path}`),
  };
}

export interface NewHub {
  name: string;
  block: string;
  capacity: number;
  /** US12: both or none; with them the hub is on the map and raises theft alerts. */
  latitude?: number;
  longitude?: number;
}

export async function registerHub(api: Api, subfleetId: number, hub: NewHub) {
  return (await api.post(`/api/v1/subfleets/${subfleetId}/hubs`, hub)) as { id: number };
}

export async function addScooter(api: Api, hubId: number) {
  return (await api.post(`/api/v1/hubs/${hubId}/scooters`, {})) as { id: number; code: string };
}

export async function myFranchiseId(api: Api): Promise<number> {
  const me = (await api.get('/api/v1/me')) as { franchiseId: number | null };
  if (me.franchiseId === null) {
    throw new Error('The account has no franchise');
  }
  return me.franchiseId;
}

export async function subfleetIdByName(
  api: Api,
  franchiseId: number,
  name: string,
): Promise<number> {
  const subfleets = (await api.get(`/api/v1/franchises/${franchiseId}/subfleets`)) as {
    id: number;
    name: string;
  }[];
  const found = subfleets.find((subfleet) => subfleet.name === name);
  if (!found) {
    throw new Error(`No subfleet named ${name}`);
  }
  return found.id;
}

export async function createSubfleet(
  api: Api,
  franchiseId: number,
  name: string,
): Promise<{ id: number }> {
  return (await api.post(`/api/v1/franchises/${franchiseId}/subfleets`, { name })) as {
    id: number;
  };
}

/** Replaces the subfleet's join link with a new, active one and returns its token. */
export async function generateJoinLink(api: Api, subfleetId: number): Promise<string> {
  const link = (await api.post(`/api/v1/subfleets/${subfleetId}/join-link`, {})) as {
    token: string;
  };
  return link.token;
}

/** US01 through the API: the public sign-up with the residence's join link, without a token. */
export async function signUpResident(
  request: APIRequestContext,
  joinToken: string,
  name: string,
  email: string,
  password: string,
): Promise<void> {
  const response = await request.post('/api/v1/residents', {
    data: { joinToken, name, email, password },
  });
  if (!response.ok()) {
    throw new Error(`Sign-up of ${email} failed with status ${response.status()}`);
  }
}
