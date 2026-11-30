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
