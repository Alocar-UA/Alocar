const EUROS = new Intl.NumberFormat('pt-PT', { style: 'currency', currency: 'EUR' });

const TIME = new Intl.DateTimeFormat('pt-PT', {
  timeZone: 'Europe/Lisbon',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
});

/** An amount in euro cents as the residents read it, e.g. 300 → "3,00 €". */
export function formatEuros(cents: number): string {
  return EUROS.format(cents / 100);
}

/** The hour and minute of an instant in Lisbon, e.g. "14:30". */
export function formatTime(instant: string): string {
  return TIME.format(new Date(instant));
}
