import { useEffect, useState } from 'react';
import { fetchSubfleet, type SubfleetDetail } from './api';

/** The address a resident opens to create an account in the residence (US01). */
function joinLinkFor(token: string): string {
  return `${window.location.origin}/aderir?token=${encodeURIComponent(token)}`;
}

/** US08: the manager gets the join link of their residence, to share it with the residents. */
export function JoinLinkPage({ subfleetId }: { subfleetId: number }) {
  const [residence, setResidence] = useState<SubfleetDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [copy, setCopy] = useState<'idle' | 'done' | 'failed'>('idle');

  useEffect(() => {
    let current = true;
    fetchSubfleet(subfleetId)
      .then((subfleet) => current && setResidence(subfleet))
      .catch((e: Error) => current && setError(e.message));
    return () => {
      current = false;
    };
  }, [subfleetId]);

  if (error) {
    return <p role="alert">Não foi possível carregar o link de adesão: {error}</p>;
  }
  if (residence === null) {
    return null;
  }
  if (!residence.joinLinkActive || !residence.joinToken) {
    return (
      <p>O link de adesão da {residence.name} está desativado. Peça um link novo ao franqueado.</p>
    );
  }

  const link = joinLinkFor(residence.joinToken);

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
      <p>
        Partilhe este link com os residentes da {residence.name}. Quem o abrir cria a sua conta
        nesta residência.
      </p>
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
