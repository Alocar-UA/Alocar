export type DayOfWeek =
  'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';

export interface Hub {
  id: number;
  name: string;
  block: string;
  capacity: number;
  /** "HH:mm:ss"; both null when the hub is open all day on its days. */
  openingTime: string | null;
  closingTime: string | null;
  /** Days the hub opens, Monday first. */
  openDays: DayOfWeek[];
  availableScooters: number;
}

/** US09: the days the hub opens and one window of hours ("HH:mm"), or no hours for all day. */
export interface OpeningHours {
  openDays: DayOfWeek[];
  openingTime: string | null;
  closingTime: string | null;
}

/** Sends a request and returns the JSON body; errors carry the server's problem detail when it has one. */
async function request<T>(url: string, init?: RequestInit): Promise<T> {
  const response = await fetch(url, init);
  if (!response.ok) {
    throw new Error(await problemDetail(response));
  }
  return response.json();
}

async function problemDetail(response: Response): Promise<string> {
  try {
    const problem = await response.json();
    if (typeof problem?.detail === 'string' && problem.detail !== '') {
      return problem.detail;
    }
  } catch {
    // no JSON body: fall back to the status code
  }
  return `HTTP ${response.status}`;
}

export function fetchHubs(): Promise<Hub[]> {
  return request<Hub[]>('/api/v1/hubs');
}

export function updateOpeningHours(hubId: number, hours: OpeningHours): Promise<Hub> {
  return request<Hub>(`/api/v1/hubs/${hubId}/opening-hours`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(hours),
  });
}

export type ScooterStatus = 'AVAILABLE' | 'IN_USE' | 'MAINTENANCE';

export interface Scooter {
  id: number;
  code: string;
  hubId: number;
  status: ScooterStatus;
}

export interface Franchise {
  id: number;
  city: string;
}

export interface Subfleet {
  id: number;
  franchiseId: number;
  name: string;
}

/** US11: a hub as the franchisee sees it, with its subfleet and the scooters there. */
export interface FleetHub {
  id: number;
  name: string;
  block: string;
  capacity: number;
  subfleetId: number;
  subfleetName: string;
  openingTime: string | null;
  closingTime: string | null;
  openDays: DayOfWeek[];
  scooters: Scooter[];
}

export interface ScooterTransfer {
  id: number;
  scooterId: number;
  scooterCode: string;
  fromHubId: number;
  fromHubName: string;
  toHubId: number;
  toHubName: string;
  transferredAt: string;
}

export interface NewHub {
  name: string;
  block: string;
  capacity: number;
}

const JSON_HEADERS = { 'Content-Type': 'application/json' };

export function fetchFranchises(): Promise<Franchise[]> {
  return request<Franchise[]>('/api/v1/franchises');
}

export function fetchSubfleets(franchiseId: number): Promise<Subfleet[]> {
  return request<Subfleet[]>(`/api/v1/franchises/${franchiseId}/subfleets`);
}

/** Every hub of the franchise, in all its subfleets. */
export function fetchFranchiseHubs(franchiseId: number): Promise<FleetHub[]> {
  return request<FleetHub[]>(`/api/v1/franchises/${franchiseId}/hubs`);
}

export function registerHub(subfleetId: number, hub: NewHub): Promise<FleetHub> {
  return request<FleetHub>(`/api/v1/subfleets/${subfleetId}/hubs`, {
    method: 'POST',
    headers: JSON_HEADERS,
    body: JSON.stringify(hub),
  });
}

export function addScooter(hubId: number): Promise<Scooter> {
  return request<Scooter>(`/api/v1/hubs/${hubId}/scooters`, { method: 'POST' });
}

export function transferScooter(scooterId: number, hubId: number): Promise<ScooterTransfer> {
  return request<ScooterTransfer>(`/api/v1/scooters/${scooterId}/transfers`, {
    method: 'POST',
    headers: JSON_HEADERS,
    body: JSON.stringify({ hubId }),
  });
}

export function fetchTransfers(scooterId: number): Promise<ScooterTransfer[]> {
  return request<ScooterTransfer[]>(`/api/v1/scooters/${scooterId}/transfers`);
}

/** US15: one subfleet in the period; `scooters` is the count now and amounts are in cents. */
export interface SubfleetIndicators {
  subfleetId: number;
  subfleetName: string;
  scooters: number;
  uses: number;
  usedMinutes: number;
  revenueCents: number;
  finesPaidCents: number;
  finesOwedCents: number;
  refusedForLackOfScooters: number;
}

/** US15: the indicators of each subfleet of a franchise for the days `from` to `to` ("yyyy-MM-dd"). */
export interface FranchiseIndicators {
  franchiseId: number;
  from: string;
  to: string;
  subfleets: SubfleetIndicators[];
}

/** A day left empty is chosen by the server: by default the month so far. */
export function fetchIndicators(
  franchiseId: number,
  period: { from?: string; to?: string } = {},
): Promise<FranchiseIndicators> {
  const params = new URLSearchParams();
  if (period.from) {
    params.set('from', period.from);
  }
  if (period.to) {
    params.set('to', period.to);
  }
  const query = params.toString();
  return request<FranchiseIndicators>(
    `/api/v1/franchises/${franchiseId}/indicators${query === '' ? '' : `?${query}`}`,
  );
}

/** US13: a maintenance ticket opened by a fault report; closedAt is null while it is open. */
export interface MaintenanceTicket {
  id: number;
  scooterId: number;
  scooterCode: string;
  hubId: number;
  hubName: string;
  description: string;
  openedAt: string;
  deadline: string;
  closedAt: string | null;
}

/** The open tickets of the franchise, the nearest deadline first. */
export function fetchMaintenanceTickets(franchiseId: number): Promise<MaintenanceTicket[]> {
  return request<MaintenanceTicket[]>(`/api/v1/franchises/${franchiseId}/maintenance-tickets`);
}

/** The technician repaired the scooter: the ticket closes and the scooter is available again. */
export function closeMaintenanceTicket(ticketId: number): Promise<MaintenanceTicket> {
  return request<MaintenanceTicket>(`/api/v1/maintenance-tickets/${ticketId}/close`, {
    method: 'POST',
  });
}
