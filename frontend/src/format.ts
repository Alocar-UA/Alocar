const EUROS = new Intl.NumberFormat('pt-PT', { style: 'currency', currency: 'EUR' });

const TIME = new Intl.DateTimeFormat('pt-PT', {
  timeZone: 'Europe/Lisbon',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
});

const DATE = new Intl.DateTimeFormat('pt-PT', {
  timeZone: 'Europe/Lisbon',
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
});

/** An amount in euro cents as the residents read it, e.g. 300 → "3,00 €". */
export function formatEuros(cents: number): string {
  return EUROS.format(cents / 100);
}

/** The hour and minute of an instant in Lisbon, e.g. "14:30". */
export function formatTime(instant: string): string {
  return TIME.format(new Date(instant));
}

/** The day and time of an instant in Lisbon, e.g. "08/12/2026 14:30". */
export function formatDateTime(instant: string): string {
  const date = new Date(instant);
  return `${DATE.format(date)} ${TIME.format(date)}`;
}

/** A day of the API ("yyyy-MM-dd") as dd/MM/yyyy, e.g. "2026-11-01" → "01/11/2026". */
export function formatDay(day: string): string {
  const [year, month, date] = day.split('-');
  return `${date}/${month}/${year}`;
}

/** Uses per scooter with one decimal, e.g. "1,1"; without scooters there is no such number. */
export function formatUsesPerScooter(uses: number, scooters: number): string {
  return scooters === 0 ? '—' : (uses / scooters).toFixed(1).replace('.', ',');
}
