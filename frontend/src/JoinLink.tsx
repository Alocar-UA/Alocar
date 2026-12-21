import { useState } from 'react';

/** The address a resident opens to create an account in the residence (US01), with a copy button. */
export function JoinLink({ token }: { token: string }) {
  const [copy, setCopy] = useState<'idle' | 'done' | 'failed'>('idle');
  const link = `${window.location.origin}/aderir?token=${encodeURIComponent(token)}`;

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
      <label htmlFor="join-link">Link de adesão</label>{' '}
      <input id="join-link" readOnly value={link} size={60} />{' '}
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
