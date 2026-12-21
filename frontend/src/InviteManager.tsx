import { inviteManager, type Subfleet } from './api';
import { InviteForm } from './InviteForm';

/** BR12: the franchisee invites the manager of one of its subfleets and hands over the link. */
export function InviteManager({ subfleets }: { subfleets: Subfleet[] }) {
  return (
    <InviteForm
      title="Convidar gestor"
      targetLabel="Subfrota do gestor"
      targets={subfleets}
      emailLabel="Email do gestor"
      invite={inviteManager}
    />
  );
}
