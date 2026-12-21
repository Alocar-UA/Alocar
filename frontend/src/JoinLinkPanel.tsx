import { useEffect, useState } from 'react';
import { disableJoinLink, fetchSubfleet, generateJoinLink, type Subfleet } from './api';
import type { Feedback } from './feedback';
import { JoinLink } from './JoinLink';

type Load =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  /** The token of the active link; null when the link is disabled. */
  | { status: 'loaded'; token: string | null };

interface Props {
  subfleet: Subfleet;
  onFeedback(feedback: Feedback): void;
}

/** US10 (UC8): the franchisee sends, replaces or disables the join link of one of its subfleets. */
export function JoinLinkPanel({ subfleet, onFeedback }: Props) {
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    // The answer for a subfleet chosen before must not replace the link of the one chosen now.
    let ignore = false;
    fetchSubfleet(subfleet.id)
      .then(({ joinToken }) => {
        if (!ignore) {
          setLoad({ status: 'loaded', token: joinToken ?? null });
        }
      })
      .catch((error: Error) => {
        if (!ignore) {
          setLoad({ status: 'error', message: error.message });
        }
      });
    return () => {
      ignore = true;
    };
  }, [subfleet.id]);

  /** Runs a change to the link: it returns the token now in force and what to tell the franchisee. */
  async function change(
    action: string,
    run: () => Promise<{ token: string | null; done: string }>,
  ) {
    setBusy(true);
    onFeedback(null);
    try {
      const { token, done } = await run();
      setLoad({ status: 'loaded', token });
      onFeedback({ kind: 'done', message: done });
    } catch (error) {
      onFeedback({
        kind: 'error',
        message: `Não foi possível ${action} o link de adesão: ${(error as Error).message}`,
      });
    } finally {
      setBusy(false);
    }
  }

  const generate = () =>
    change('gerar', async () => ({
      token: (await generateJoinLink(subfleet.id)).token,
      done: `Link de adesão novo gerado para ${subfleet.name}. O anterior deixou de funcionar.`,
    }));

  const disable = () =>
    change('desativar', async () => {
      await disableJoinLink(subfleet.id);
      return {
        token: null,
        done: `Link de adesão de ${subfleet.name} desativado. Quem já aderiu mantém a conta.`,
      };
    });

  return (
    <section aria-label="Adesão dos residentes">
      <h3>Adesão dos residentes</h3>
      {load.status === 'loading' && <p>A carregar o link de adesão…</p>}
      {load.status === 'error' && (
        <p role="alert">Não foi possível carregar o link de adesão: {load.message}</p>
      )}
      {load.status === 'loaded' && (
        <>
          {load.token === null ? (
            <p>
              O link de adesão está desativado: ninguém cria conta nesta residência até gerar um
              link novo.
            </p>
          ) : (
            <>
              <p>
                Envie este link aos residentes para criarem a sua conta. Gerar um link novo faz com
                que este deixe de funcionar.
              </p>
              <div className="join-link">
                <JoinLink key={load.token} token={load.token} />
              </div>
            </>
          )}
          <p className="join-link-actions">
            <button type="button" disabled={busy} onClick={generate}>
              Gerar link novo
            </button>{' '}
            {load.token !== null && (
              <button type="button" disabled={busy} onClick={disable}>
                Desativar link
              </button>
            )}
          </p>
        </>
      )}
    </section>
  );
}
