import type { DayOfWeek } from './api';

/** The days of the week, Monday first, with their Portuguese names. */
export const DAYS: { value: DayOfWeek; label: string; short: string }[] = [
  { value: 'MONDAY', label: 'Segunda-feira', short: 'seg' },
  { value: 'TUESDAY', label: 'Terça-feira', short: 'ter' },
  { value: 'WEDNESDAY', label: 'Quarta-feira', short: 'qua' },
  { value: 'THURSDAY', label: 'Quinta-feira', short: 'qui' },
  { value: 'FRIDAY', label: 'Sexta-feira', short: 'sex' },
  { value: 'SATURDAY', label: 'Sábado', short: 'sáb' },
  { value: 'SUNDAY', label: 'Domingo', short: 'dom' },
];

interface Schedule {
  openDays: DayOfWeek[];
  openingTime: string | null;
  closingTime: string | null;
}

export function isAlwaysOpen(schedule: Schedule): boolean {
  return schedule.openingTime === null && schedule.openDays.length === DAYS.length;
}

/** "aberto das 08:00 às 20:00 (seg, ter)"; the days are left out when the hub opens every day. */
export function describeSchedule(schedule: Schedule): string {
  const hours =
    schedule.openingTime === null || schedule.closingTime === null
      ? 'aberto 24 horas'
      : `aberto das ${schedule.openingTime.slice(0, 5)} às ${schedule.closingTime.slice(0, 5)}`;
  if (schedule.openDays.length === DAYS.length) {
    return hours;
  }
  const days = DAYS.filter((day) => schedule.openDays.includes(day.value)).map((day) => day.short);
  return `${hours} (${days.join(', ')})`;
}
