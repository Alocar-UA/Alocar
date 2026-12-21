import { inviteHolder, type Franchise } from './api';
import { InviteForm } from './InviteForm';

interface Props {
  franchises: Franchise[];
  onInvited(franchiseId: number): void;
}

/**
 * US16: the franchisor invites the holder of a franchise that has no active one: the first link was
 * lost, expired or went to the wrong email, or nobody was invited yet.
 */
export function InviteHolder({ franchises, onInvited }: Props) {
  return (
    <InviteForm
      title="Convidar titular"
      targetLabel="Franquia"
      targets={franchises.map(({ id, city }) => ({ id, name: city }))}
      placeholder="Escolha uma franquia"
      emailLabel="Email para o convite"
      invite={inviteHolder}
      onInvited={onInvited}
    >
      <p>
        <small>
          Para uma franquia sem titular ou cujo titular ainda não ativou a conta. O link anterior
          deixa de funcionar.
        </small>
      </p>
    </InviteForm>
  );
}
