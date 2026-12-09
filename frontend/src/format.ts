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
