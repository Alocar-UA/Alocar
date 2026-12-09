import type { ScooterStatus } from './api';

/** How each state of a scooter is shown to the franchisee and the manager. */
export const STATUS_LABEL: Record<ScooterStatus, string> = {
  AVAILABLE: 'disponível',
  IN_USE: 'em uso',
  MAINTENANCE: 'em manutenção',
  POSSIBLE_THEFT: 'possível roubo',
  RETIRED: 'retirada',
};
