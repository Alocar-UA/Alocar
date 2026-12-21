import { clearSession, loadSession, type Me, type Role } from './session';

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
  /** US12: where the hub is; both null when it is not on the map. */
  latitude?: number | null;
  longitude?: number | null;
}

/** US09: the days the hub opens and one window of hours ("HH:mm"), or no hours for all day. */
export interface OpeningHours {
  openDays: DayOfWeek[];
  openingTime: string | null;
  closingTime: string | null;
}

let unauthorizedHandler: (() => void) | null = null;

/** Registers what to do when an authenticated request finds the session no longer valid. */
export function setUnauthorizedHandler(handler: (() => void) | null): void {
  unauthorizedHandler = handler;
}

interface RequestOptions {
  /** Login, /me during login, activation and sign-up: no stored Bearer token, and every error carries the server's detail. */
  anonymous?: boolean;
}

/** Sends a request and returns the JSON body; errors carry the server's problem detail when it has one. */
async function request<T>(url: string, init?: RequestInit, options?: RequestOptions): Promise<T> {
  const anonymous = options?.anonymous === true;
  const session = anonymous ? null : loadSession();
  const sentToken = session?.token;
  // An Authorization header given by the caller wins over the stored session's token.
  const headers = {
    ...(session && { Authorization: `Bearer ${session.token}` }),
    ...(init?.headers as Record<string, string> | undefined),
  };
  const response = await fetch(url, { ...init, headers });
  if (!response.ok) {
    if (!anonymous && response.status === 401) {
      // A late 401 for an older token must not end a session started since.
      const current = loadSession();
      if (current === null || current.token === sentToken) {
        clearSession();
        unauthorizedHandler?.();
      }
      throw new Error('Sessão terminada');
    }
    if (!anonymous && response.status === 403) {
      throw new Error('Sem permissão');
    }
    throw new Error(await problemDetail(response));
  }
  if (response.status === 204) {
    return undefined as T;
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

/** US12: POSSIBLE_THEFT (seen away from its hub) and RETIRED (lost) cannot be picked up. */
export type ScooterStatus = 'AVAILABLE' | 'IN_USE' | 'MAINTENANCE' | 'POSSIBLE_THEFT' | 'RETIRED';

export interface Scooter {
  id: number;
  code: string;
  hubId: number;
  status: ScooterStatus;
}

/** US03: the scooters at a hub (the resident picks one of the AVAILABLE ones). */
export function fetchHubScooters(hubId: number): Promise<Scooter[]> {
  return request<Scooter[]>(`/api/v1/hubs/${hubId}/scooters`);
}

/** US07: the maintenance ticket a fault report opened; the scooter is in maintenance (BR11). */
export interface FaultReport {
  ticketId: number;
  scooterId: number;
  scooterStatus: ScooterStatus;
  description: string;
  reportedAt: string;
  deadline: string;
}

/** US07: reports a fault on an available scooter; the resident comes from the token. */
export function reportFault(scooterId: number, description: string): Promise<FaultReport> {
  return request<FaultReport>(`/api/v1/scooters/${scooterId}/faults`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ description }),
  });
}

/** US03: the tariff of the uses that start now at the hub, in euro cents (BR4, BR8). */
export interface HubTariff {
  hubId: number;
  ratePerMinuteCents: number;
  finePerLateMinuteCents: number;
  fineThresholdMinutes: number;
  minDurationMinutes: number;
  maxDurationMinutes: number;
}

export function fetchHubTariff(hubId: number): Promise<HubTariff> {
  return request<HubTariff>(`/api/v1/hubs/${hubId}/tariff`);
}

/** US14: the rate per minute and the late fine per minute of a franchise, in euro cents (BR4, BR8). */
export interface FranchiseTariff {
  franchiseId: number;
  ratePerMinuteCents: number;
  finePerLateMinuteCents: number;
}

export function fetchFranchiseTariff(franchiseId: number): Promise<FranchiseTariff> {
  return request<FranchiseTariff>(`/api/v1/franchises/${franchiseId}/tariff`);
}

/** US14: sets both rates; the uses already started keep theirs. */
export function defineFranchiseTariff(
  franchiseId: number,
  rates: { ratePerMinuteCents: number; finePerLateMinuteCents: number },
): Promise<FranchiseTariff> {
  return request<FranchiseTariff>(`/api/v1/franchises/${franchiseId}/tariff`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(rates),
  });
}

/** A use of a scooter (UC2–UC4), as the server returns it; instants in ISO 8601. */
export interface Use {
  id: number;
  residentId: number;
  scooterId: number;
  scooterCode: string;
  hubId: number;
  startedAt: string;
  durationMinutes: number;
  expectedEndAt: string;
  amountPaidCents: number;
  endedAt: string | null;
  lateMinutes: number | null;
  fineCents: number | null;
  active: boolean;
  /** US09 (UC6): the hub's hours changed during the use and it now closes before the expected end. */
  hubClosesBeforeExpectedEnd: boolean;
  /**
   * US05: ENDS_SOON when the chosen time ends soon (alocar.uses.return-warning-before), LATE once it is
   * over and the scooter is not back; null otherwise and once the use ended.
   */
  returnWarning: 'ENDS_SOON' | 'LATE' | null;
  /** US04: the scooter reports it is not locked at its hub, so only locking it there ends the use. */
  awaitingLock: boolean;
  /** US12: the franchisee declared the scooter lost, which ended the use. */
  lost: boolean;
}

/** US03: picks up the scooter and pays the chosen duration up front; the resident comes from the token. */
export function startUse(scooterId: number, durationMinutes: number): Promise<Use> {
  return request<Use>('/api/v1/uses', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ scooterId, durationMinutes }),
  });
}

/** US04, US06: the resident's current and previous uses, most recent first. */
export function fetchUses(residentId: number): Promise<Use[]> {
  return request<Use[]>(`/api/v1/residents/${residentId}/uses`);
}

/** US06: a payment of a use or of its fine (BR8), as the server returns it; amounts in euro cents. */
export interface Payment {
  id: number;
  useId: number;
  scooterCode: string;
  /** USE: the chosen duration (BR4); FINE: late return (BR8); LOSS: scooter declared lost (US12). */
  kind: 'USE' | 'FINE' | 'LOSS';
  amountCents: number;
  /** REFUNDED / WAIVED: a loss fine given back or cancelled because the scooter came back (US12). */
  status: 'PAID' | 'DECLINED' | 'REFUNDED' | 'WAIVED';
  createdAt: string;
}

/** US06: the resident's payments, most recent first. */
export function fetchPayments(residentId: number): Promise<Payment[]> {
  return request<Payment[]>(`/api/v1/residents/${residentId}/payments`);
}

/** US04: returns the scooter at a hub; it must be the pick-up hub (BR7). The answer has the delay and fine (BR8). */
export function returnScooter(useId: number, hubId: number): Promise<Use> {
  return request<Use>(`/api/v1/uses/${useId}/return`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ hubId }),
  });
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
  /** US12: where the hub is; both null when it is not on the map (no theft alerts for its scooters). */
  latitude: number | null;
  longitude: number | null;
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
  /** US12: both or none; left out, the hub is not on the map. */
  latitude?: number;
  longitude?: number;
}

const JSON_HEADERS = { 'Content-Type': 'application/json' };

/**
 * US08: a subfleet as its manager (or franchisee) reads it. The token of the join link only comes
 * while the link is active.
 */
export interface SubfleetDetail {
  id: number;
  franchiseId: number;
  name: string;
  joinLinkActive: boolean;
  joinToken?: string | null;
}

export function fetchSubfleet(subfleetId: number): Promise<SubfleetDetail> {
  return request<SubfleetDetail>(`/api/v1/subfleets/${subfleetId}`);
}

/** US10: the subfleet of a client residence; it starts with an active join link. */
export function createSubfleet(franchiseId: number, name: string): Promise<SubfleetDetail> {
  return request<SubfleetDetail>(`/api/v1/franchises/${franchiseId}/subfleets`, {
    method: 'POST',
    headers: JSON_HEADERS,
    body: JSON.stringify({ name }),
  });
}

/** US10: replaces the join link with a new, active one; the previous link stops working. */
export function generateJoinLink(subfleetId: number): Promise<{ token: string }> {
  return request<{ token: string }>(`/api/v1/subfleets/${subfleetId}/join-link`, {
    method: 'POST',
  });
}

/** US10: refuses new accounts through the join link; residents who already joined keep theirs. */
export function disableJoinLink(subfleetId: number): Promise<void> {
  return request<void>(`/api/v1/subfleets/${subfleetId}/join-link`, { method: 'DELETE' });
}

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

export interface RegisteredFranchise {
  franchiseId: number;
  city: string;
  holderEmail: string;
  activationToken: string;
  activationExpiresAt: string;
}

export interface Invitation {
  accountId: number;
  email: string;
  role: Role;
  activationToken: string;
  activationExpiresAt: string;
}

export function login(
  email: string,
  password: string,
): Promise<{ token: string; expiresAt: string }> {
  return request(
    '/api/v1/auth/login',
    { method: 'POST', headers: JSON_HEADERS, body: JSON.stringify({ email, password }) },
    { anonymous: true },
  );
}

/**
 * Takes the token explicitly: it is not stored until the sign-in completes. It takes the anonymous
 * path, so a 401 here is a failed login, not the end of a session.
 */
export function fetchMe(token: string): Promise<Me> {
  return request<Me>(
    '/api/v1/me',
    { headers: { Authorization: `Bearer ${token}` } },
    { anonymous: true },
  );
}

export function activateAccount(token: string, password: string): Promise<void> {
  return request<void>(
    '/api/v1/activations',
    { method: 'POST', headers: JSON_HEADERS, body: JSON.stringify({ token, password }) },
    { anonymous: true },
  );
}

/** US01: the account a resident created through the residence's join link. */
export interface Resident {
  id: number;
  name: string;
  email: string;
  subfleetId: number;
  subfleetName: string;
}

/** US01: public sign-up through the join link; the new account joins that subfleet (BR2). */
export function signUp(
  joinToken: string,
  name: string,
  email: string,
  password: string,
): Promise<Resident> {
  return request<Resident>(
    '/api/v1/residents',
    {
      method: 'POST',
      headers: JSON_HEADERS,
      body: JSON.stringify({ joinToken, name, email, password }),
    },
    { anonymous: true },
  );
}

export function registerFranchise(city: string, holderEmail: string): Promise<RegisteredFranchise> {
  return request<RegisteredFranchise>('/api/v1/franchises', {
    method: 'POST',
    headers: JSON_HEADERS,
    body: JSON.stringify({ city, holderEmail }),
  });
}

/** US16: a new activation link for the holder of a franchise without an active one. */
export function inviteHolder(franchiseId: number, email: string): Promise<Invitation> {
  return request<Invitation>(`/api/v1/franchises/${franchiseId}/holder`, {
    method: 'POST',
    headers: JSON_HEADERS,
    body: JSON.stringify({ email }),
  });
}

export function inviteManager(subfleetId: number, email: string): Promise<Invitation> {
  return request<Invitation>(`/api/v1/subfleets/${subfleetId}/manager`, {
    method: 'POST',
    headers: JSON_HEADERS,
    body: JSON.stringify({ email }),
  });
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
  return request<FranchiseIndicators>(
    `/api/v1/franchises/${franchiseId}/indicators${periodQuery(period)}`,
  );
}

/** The days of a period as "?from=…&to=…", leaving out those not given; "" without any. */
function periodQuery(period: { from?: string; to?: string }): string {
  const params = new URLSearchParams();
  if (period.from) {
    params.set('from', period.from);
  }
  if (period.to) {
    params.set('to', period.to);
  }
  const query = params.toString();
  return query === '' ? '' : `?${query}`;
}

/** US17: one franchise of the network, its subfleets added up (the US15 columns, in cents). */
export interface FranchiseTotals {
  franchiseId: number;
  city: string;
  subfleets: number;
  scooters: number;
  uses: number;
  usedMinutes: number;
  revenueCents: number;
  finesPaidCents: number;
  finesOwedCents: number;
  refusedForLackOfScooters: number;
}

/** US17: every franchise of the network, by city, for the days `from` to `to` ("yyyy-MM-dd"). */
export interface NetworkIndicators {
  from: string;
  to: string;
  franchises: FranchiseTotals[];
}

/** US17 (franchisor only): a day left empty is chosen by the server, by default the month so far. */
export function fetchNetworkIndicators(
  period: { from?: string; to?: string } = {},
): Promise<NetworkIndicators> {
  return request<NetworkIndicators>(`/api/v1/network/indicators${periodQuery(period)}`);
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

/** BR12: the open tickets of one residence, for its manager (read only). */
export function fetchSubfleetMaintenanceTickets(subfleetId: number): Promise<MaintenanceTicket[]> {
  return request<MaintenanceTicket[]>(`/api/v1/subfleets/${subfleetId}/maintenance-tickets`);
}

/** The technician repaired the scooter: the ticket closes and the scooter is available again. */
export function closeMaintenanceTicket(ticketId: number): Promise<MaintenanceTicket> {
  return request<MaintenanceTicket>(`/api/v1/maintenance-tickets/${ticketId}/close`, {
    method: 'POST',
  });
}

/** US12 (BR9): a scooter on the live map; the position fields are null while it never reported. */
export interface ScooterPosition {
  scooterId: number;
  scooterCode: string;
  status: ScooterStatus;
  hubId: number;
  hubName: string;
  latitude: number | null;
  longitude: number | null;
  speedKmh: number | null;
  recordedAt: string | null;
}

/** US12: every scooter of the franchise at its last position (franchisee, franchisor). */
export function fetchFranchisePositions(franchiseId: number): Promise<ScooterPosition[]> {
  return request<ScooterPosition[]>(`/api/v1/franchises/${franchiseId}/scooter-positions`);
}

/** US12: every scooter of one residence at its last position (its manager, BR12). */
export function fetchSubfleetPositions(subfleetId: number): Promise<ScooterPosition[]> {
  return request<ScooterPosition[]>(`/api/v1/subfleets/${subfleetId}/scooter-positions`);
}

export type AlertKind = 'THEFT' | 'SPEEDING';
export type AlertStatus = 'OPEN' | 'RECOVERED' | 'LOST' | 'DISMISSED' | 'TICKET_OPENED';

/** US12 (BR10, revised): an alert raised by the telemetry, where the scooter was when it opened. */
export interface ScooterAlert {
  id: number;
  kind: AlertKind;
  status: AlertStatus;
  scooterId: number;
  scooterCode: string;
  scooterStatus: ScooterStatus;
  hubId: number;
  hubName: string;
  openedAt: string;
  latitude: number;
  longitude: number;
  speedKmh: number | null;
  closedAt: string | null;
  ticketId: number | null;
}

/** US12: the open alerts of the franchise, the most recent first (franchisee, franchisor). */
export function fetchFranchiseAlerts(franchiseId: number): Promise<ScooterAlert[]> {
  return request<ScooterAlert[]>(`/api/v1/franchises/${franchiseId}/alerts`);
}

/** US12: the open alerts of one residence (its manager reads them, BR12). */
export function fetchSubfleetAlerts(subfleetId: number): Promise<ScooterAlert[]> {
  return request<ScooterAlert[]>(`/api/v1/subfleets/${subfleetId}/alerts`);
}

/** What the franchisee does with an alert: recovered or lost (THEFT), dismissed (SPEEDING). */
export type AlertAction = 'recovery' | 'loss' | 'dismissal';

export function closeAlert(alertId: number, action: AlertAction): Promise<ScooterAlert> {
  return request<ScooterAlert>(`/api/v1/alerts/${alertId}/${action}`, { method: 'POST' });
}

/** SPEEDING: the scooter goes to maintenance with a ticket (US13). */
export function openAlertTicket(alertId: number): Promise<MaintenanceTicket> {
  return request<MaintenanceTicket>(`/api/v1/alerts/${alertId}/ticket`, { method: 'POST' });
}

/**
 * US12 (decided by the PO on 13/12/2026): a scooter a resident did not return. lostAt is null while it
 * is only late; once declared lost, the loss fine may be waived until lossFineWaivableUntil.
 * lossFineWaived (SCRUM-1019): the fine was waived but the hub had no place, so the scooter waits.
 */
export interface OverdueUse {
  useId: number;
  residentName: string;
  scooterId: number;
  scooterCode: string;
  scooterStatus: ScooterStatus;
  hubId: number;
  hubName: string;
  expectedEndAt: string;
  lateMinutes: number;
  lostAt: string | null;
  lossFineWaivableUntil: string | null;
  lossFineWaived: boolean;
}

export function fetchFranchiseOverdueUses(franchiseId: number): Promise<OverdueUse[]> {
  return request<OverdueUse[]>(`/api/v1/franchises/${franchiseId}/overdue-uses`);
}

export function fetchSubfleetOverdueUses(subfleetId: number): Promise<OverdueUse[]> {
  return request<OverdueUse[]>(`/api/v1/subfleets/${subfleetId}/overdue-uses`);
}

/** The scooter is declared lost: the use ends, the late fine and the loss fine are charged. */
export function declareUseLost(useId: number): Promise<OverdueUse> {
  return request<OverdueUse>(`/api/v1/uses/${useId}/loss`, { method: 'POST' });
}

/**
 * The lost scooter came back intact: the loss fine is refunded (or cancelled, if still owed). The scooter
 * is available if its hub has a place, or in maintenance if it has an open ticket (BR11); with no place it
 * waits (scooterStatus RETIRED, lossFineWaived).
 */
export function waiveLossFine(useId: number): Promise<OverdueUse> {
  return request<OverdueUse>(`/api/v1/uses/${useId}/loss-waiver`, { method: 'POST' });
}

/** SCRUM-1019: a scooter waiting for a place goes back to its hub, once the hub has one (409 HUB_FULL). */
export function returnLostScooter(useId: number): Promise<OverdueUse> {
  return request<OverdueUse>(`/api/v1/uses/${useId}/lost-scooter-return`, { method: 'POST' });
}

/** US12: one reading on the route of a scooter that may have been stolen. */
export interface RoutePoint {
  latitude: number;
  longitude: number;
  speedKmh: number | null;
  recordedAt: string;
}

/** US12: the route since a THEFT alert opened; only the franchisee may see it (RGPD). */
export function fetchAlertRoute(alertId: number): Promise<RoutePoint[]> {
  return request<RoutePoint[]>(`/api/v1/alerts/${alertId}/route`);
}
