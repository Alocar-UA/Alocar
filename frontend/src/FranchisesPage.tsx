import { useCallback, useEffect, useState, type FormEvent } from 'react';
import {
  fetchFranchises,
  registerFranchise,
  type Franchise,
  type RegisteredFranchise,
} from './api';
import { ActivationLink } from './ActivationLink';
import { InviteHolder } from './InviteHolder';

/**
 * US16: the franchisor lists the franchises, registers a new one, handing the holder an activation
 * link, and invites the holder again when that link was lost or expired.
 */
export function FranchisesPage() {
  // The last list read stays when reading it again fails, with the forms and links that depend on it.
  const [franchises, setFranchises] = useState<Franchise[] | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [city, setCity] = useState('');
  const [holderEmail, setHolderEmail] = useState('');
  const [registered, setRegistered] = useState<RegisteredFranchise | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const load = useCallback(() => {
    return fetchFranchises()
      .then((loaded) => {
        setFranchises(loaded);
        setLoadError(null);
      })
      .catch((e: Error) => setLoadError(e.message));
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
      {franchises === null && !loadError && <p>A carregar franquias…</p>}
      {loadError && <p role="alert">Não foi possível carregar as franquias: {loadError}</p>}
      {franchises?.length === 0 && !loadError && <p>Ainda não existem franquias.</p>}
      {franchises !== null && franchises.length > 0 && (
        <ul aria-label="Franquias">
          {franchises.map((franchise) => (
            <li key={franchise.id}>{franchise.city}</li>
          ))}
        </ul>
      )}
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
            key={registered.activationToken}
            email={registered.holderEmail}
            token={registered.activationToken}
            expiresAt={registered.activationExpiresAt}
          />
        )}
      </section>
      {franchises !== null && franchises.length > 0 && (
        <InviteHolder
          franchises={franchises}
          // The new link replaces the one of the registration, if it is for the same franchise.
          onInvited={(franchiseId) =>
            setRegistered((shown) => (shown?.franchiseId === franchiseId ? null : shown))
          }
        />
      )}
    </>
  );
}
