import { useId, useState, type FormEvent, type ReactNode } from 'react';
import { ActivationLink } from './ActivationLink';
import type { Invitation } from './api';

interface Props {
  title: string;
  /** What the person is invited to: the franchise or the subfleet. */
  targetLabel: string;
  targets: { id: number; name: string }[];
  /** With a placeholder nothing is chosen at first; without one, the first target is. */
  placeholder?: string;
  emailLabel: string;
  invite(targetId: number, email: string): Promise<Invitation>;
  onInvited?(targetId: number): void;
  /** Explains the form, below it. */
  children?: ReactNode;
}

/** BR12: invites someone by email and shows the activation link to hand over. */
export function InviteForm({
  title,
  targetLabel,
  targets,
  placeholder,
  emailLabel,
  invite,
  onInvited,
  children,
}: Props) {
  const id = useId();
  const [targetId, setTargetId] = useState(placeholder ? '' : String(targets[0]?.id ?? ''));
  const [email, setEmail] = useState('');
  const [invitation, setInvitation] = useState<Invitation | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (busy) {
      return;
    }
    setBusy(true);
    setError(null);
    const target = Number(targetId);
    try {
      setInvitation(await invite(target, email));
      setEmail('');
      onInvited?.(target);
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section aria-label={title}>
      <h3>{title}</h3>
      <form onSubmit={submit}>
        <label htmlFor={`${id}-target`}>{targetLabel}</label>{' '}
        <select
          id={`${id}-target`}
          required
          value={targetId}
          onChange={(e) => setTargetId(e.target.value)}
        >
          {placeholder && (
            <option value="" disabled>
              {placeholder}
            </option>
          )}
          {targets.map((target) => (
            <option key={target.id} value={target.id}>
              {target.name}
            </option>
          ))}
        </select>{' '}
        <label htmlFor={`${id}-email`}>{emailLabel}</label>{' '}
        <input
          id={`${id}-email`}
          type="email"
          required
          value={email}
          onChange={(e) => setEmail(e.target.value)}
        />{' '}
        <button type="submit" disabled={busy}>
          Convidar
        </button>
        {children}
      </form>
      {error && <p role="alert">{error}</p>}
      {invitation && (
        // Refused invitations keep the last link; a new link starts again, not copied yet.
        <ActivationLink
          key={invitation.activationToken}
          email={invitation.email}
          token={invitation.activationToken}
          expiresAt={invitation.activationExpiresAt}
        />
      )}
    </section>
  );
}
