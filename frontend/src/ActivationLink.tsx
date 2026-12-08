import { useState } from 'react';

interface Props {
  email: string;
  token: string;
  expiresAt: string;
}

/** BR12: the activation link the inviter hands over, with a copy button where the browser allows it. */
export function ActivationLink({ email, token, expiresAt }: Props) {
  const [copy, setCopy] = useState<'idle' | 'done' | 'failed'>('idle');
  const link = `${window.location.origin}/ativar?token=${encodeURIComponent(token)}`;

  async function copyLink() {
    try {
      await navigator.clipboard.writeText(link);
      setCopy('done');
    } catch {
      setCopy('failed');
    }
  }

  return (
    <>
      <p role="status">
        Envie este link a {email}. É válido até {new Date(expiresAt).toLocaleString('pt-PT')}.
      </p>
      <label htmlFor="activation-link">Link de ativação</label>{' '}
      <input id="activation-link" readOnly value={link} size={60} />{' '}
      {navigator.clipboard && (
        <button type="button" onClick={copyLink}>
          Copiar
        </button>
      )}
      {copy === 'done' && <span role="status"> Link copiado.</span>}
      {copy === 'failed' && <p role="alert">Não foi possível copiar; copie o link à mão.</p>}
    </>
  );
}
