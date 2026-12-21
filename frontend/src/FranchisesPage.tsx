import { useCallback, useEffect, useState, type FormEvent } from 'react';
import {
  fetchFranchises,
  registerFranchise,
  type Franchise,
  type RegisteredFranchise,
} from './api';
import { ActivationLink } from './ActivationLink';
import { InviteHolder } from './InviteHolder';

type State =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'loaded'; franchises: Franchise[] };

/**
 * US16: the franchisor lists the franchises, registers a new one, handing the holder an activation
 * link, and invites the holder again when that link was lost or expired.
 */
export function FranchisesPage() {
  const [state, setState] = useState<State>({ status: 'loading' });
  const [city, setCity] = useState('');
  const [holderEmail, setHolderEmail] = useState('');
  const [registered, setRegistered] = useState<RegisteredFranchise | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const load = useCallback(() => {
    return fetchFranchises()
      .then((franchises) => setState({ status: 'loaded', franchises }))
      .catch((e: Error) => setState({ status: 'error', message: e.message }));
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (busy) {
      return;
    }
    setBusy(true);
    setError(null);
    setRegistered(null);
    try {
      setRegistered(await registerFranchise(city, holderEmail));
      setCity('');
      setHolderEmail('');
      await load();
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      {state.status === 'loading' && <p>A carregar franquias…</p>}
      {state.status === 'error' && (
        <p role="alert">Não foi possível carregar as franquias: {state.message}</p>
      )}
      {state.status === 'loaded' &&
        (state.franchises.length === 0 ? (
          <p>Ainda não existem franquias.</p>
        ) : (
          <ul aria-label="Franquias">
            {state.franchises.map((franchise) => (
              <li key={franchise.id}>{franchise.city}</li>
            ))}
          </ul>
        ))}
      <section aria-label="Registar franquia">
        <h3>Registar franquia</h3>
        <form onSubmit={submit}>
          <label htmlFor="franchise-city">Cidade</label>{' '}
          <input
            id="franchise-city"
            required
            value={city}
            onChange={(e) => setCity(e.target.value)}
          />{' '}
          <label htmlFor="franchise-holder">Email do titular</label>{' '}
          <input
            id="franchise-holder"
            type="email"
            required
            value={holderEmail}
            onChange={(e) => setHolderEmail(e.target.value)}
          />{' '}
          <button type="submit" disabled={busy}>
            Registar
          </button>
        </form>
        {error && <p role="alert">{error}</p>}
        {registered && (
          <ActivationLink
            email={registered.holderEmail}
            token={registered.activationToken}
            expiresAt={registered.activationExpiresAt}
          />
        )}
      </section>
      {state.status === 'loaded' && state.franchises.length > 0 && (
        // The new link may replace the one of the registration, so that one is not shown any more.
        <InviteHolder franchises={state.franchises} onInvited={() => setRegistered(null)} />
      )}
    </>
  );
}
