import { useState, type FormEvent } from 'react';
import { inviteManager, type Invitation, type Subfleet } from './api';

/** BR12: the franchisee invites the manager of one of its subfleets and hands over the link. */
export function InviteManager({ subfleets }: { subfleets: Subfleet[] }) {
  const [subfleetId, setSubfleetId] = useState(subfleets[0]?.id ?? 0);
  const [email, setEmail] = useState('');
  const [invitation, setInvitation] = useState<Invitation | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setInvitation(null);
    try {
      setInvitation(await inviteManager(subfleetId, email));
      setEmail('');
    } catch (e) {
      setError((e as Error).message);
    }
  }

  const link = invitation
    ? `${window.location.origin}/ativar?token=${invitation.activationToken}`
    : '';

  return (
    <section aria-label="Convidar gestor">
      <h3>Convidar gestor</h3>
      <form onSubmit={submit}>
        <label htmlFor="invite-subfleet">Subfrota</label>{' '}
        <select
          id="invite-subfleet"
          value={subfleetId}
          onChange={(e) => setSubfleetId(Number(e.target.value))}
        >
          {subfleets.map((subfleet) => (
            <option key={subfleet.id} value={subfleet.id}>
              {subfleet.name}
            </option>
          ))}
        </select>{' '}
        <label htmlFor="invite-email">Email do gestor</label>{' '}
        <input
          id="invite-email"
          type="email"
          required
          value={email}
          onChange={(e) => setEmail(e.target.value)}
        />{' '}
        <button type="submit">Convidar</button>
      </form>
      {error && <p role="alert">{error}</p>}
      {invitation && (
        <>
          <p role="status">
            Envie este link a {invitation.email}. É válido até{' '}
            {new Date(invitation.activationExpiresAt).toLocaleString('pt-PT')}.
          </p>
          <label htmlFor="invite-link">Link de ativação</label>{' '}
          <input id="invite-link" readOnly value={link} size={60} />{' '}
          {navigator.clipboard && (
            <button type="button" onClick={() => navigator.clipboard.writeText(link)}>
              Copiar
            </button>
          )}
        </>
      )}
    </section>
  );
}
