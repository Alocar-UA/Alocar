import { describe, expect, it } from 'vitest';
import { formatDateTime, formatDay, formatEuros, formatTime, formatUsesPerScooter } from './format';

/** Intl puts a no-break space before the euro sign; compare with plain spaces. */
function plain(text: string): string {
  return text.replace(/\s/g, ' ');
}

describe('formatEuros', () => {
  it('shows cents as euros in Portuguese', () => {
    expect(plain(formatEuros(300))).toBe('3,00 €');
    expect(plain(formatEuros(20))).toBe('0,20 €');
    expect(plain(formatEuros(0))).toBe('0,00 €');
  });

  it('groups thousands', () => {
    expect(plain(formatEuros(240_000))).toBe('2400,00 €');
    expect(plain(formatEuros(1_234_567))).toBe('12 345,67 €');
  });
});

describe('formatTime', () => {
  it('shows the hour in Lisbon, in winter (UTC) and in summer (UTC+1)', () => {
    expect(formatTime('2026-12-08T14:30:00Z')).toBe('14:30');
    expect(formatTime('2026-07-01T13:30:00Z')).toBe('14:30');
  });

  it('uses 24 hours with leading zeros', () => {
    expect(formatTime('2026-12-08T09:05:00Z')).toBe('09:05');
    expect(formatTime('2026-12-08T23:59:00Z')).toBe('23:59');
  });
});

describe('formatDateTime', () => {
  it('shows the day and the hour in Lisbon, in winter (UTC) and in summer (UTC+1)', () => {
    expect(formatDateTime('2026-12-08T14:30:00Z')).toBe('08/12/2026 14:30');
    expect(formatDateTime('2026-07-01T13:30:00Z')).toBe('01/07/2026 14:30');
  });

  it('uses the Lisbon day around midnight', () => {
    expect(formatDateTime('2026-06-30T23:30:00Z')).toBe('01/07/2026 00:30');
    expect(formatDateTime('2026-12-31T23:59:00Z')).toBe('31/12/2026 23:59');
  });
});

describe('formatDay', () => {
  it('shows a day of the API (yyyy-MM-dd) as dd/MM/yyyy', () => {
    expect(formatDay('2026-11-01')).toBe('01/11/2026');
  });
});

describe('formatUsesPerScooter', () => {
  it('shows one decimal with a comma', () => {
    expect(formatUsesPerScooter(8, 7)).toBe('1,1');
    expect(formatUsesPerScooter(6, 3)).toBe('2,0');
  });

  it('has no number without scooters', () => {
    expect(formatUsesPerScooter(0, 0)).toBe('—');
  });
});
