export type Role = 'franchisor' | 'franchisee' | 'manager' | 'resident';

export const DEMO: Record<Role, { email: string }> = {
  franchisor: { email: 'franqueador@alocar.demo' },
  franchisee: { email: 'franqueado.valedaria@alocar.demo' },
  manager: { email: 'gestor.acacias@alocar.demo' },
  resident: { email: 'tiago.mendes.1@exemplo.pt' },
};
