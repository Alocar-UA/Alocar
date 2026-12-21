import { useEffect, useState } from 'react';
import { fetchSubfleet, type SubfleetDetail } from './api';
import { JoinLink } from './JoinLink';

/** US08: the manager gets the join link of their residence, to share it with the residents. */
export function JoinLinkPage({ subfleetId }: { subfleetId: number }) {
  const [residence, setResidence] = useState<SubfleetDetail | null>(null);
  const [error, setError] = useState<string | null>(null);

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

  return (
    <>
      <p>
        Partilhe este link com os residentes da {residence.name}. Quem o abrir cria a sua conta
        nesta residência.
      </p>
      <JoinLink token={residence.joinToken} />
    </>
  );
}
