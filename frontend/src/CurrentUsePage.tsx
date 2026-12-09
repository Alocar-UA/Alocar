import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { fetchHubs, fetchUses, returnScooter, type Use } from './api';
import { formatEuros, formatTime } from './format';

type Load =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'loaded'; use: Use | null; hubName: string };

/** What the resident is told after giving the scooter back: the delay and the fine, if any (BR8). */
function describeReturn(use: Use): string {
  const late = use.lateMinutes ?? 0;
  const fine = use.fineCents ?? 0;
  if (fine > 0) {
    return `Trotinete devolvida com ${late} min de atraso. Coima: ${formatEuros(fine)}.`;
  }
  if (late > 0) {
    return `Trotinete devolvida com ${late} min de atraso. Sem coima (só a partir de 10 min).`;
  }
  return 'Trotinete devolvida. Sem coima.';
}

/** US04 (UC3): the resident's use in progress and the return of the scooter at the pick-up hub. */
export function CurrentUsePage({ residentId }: { residentId: number }) {
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [returned, setReturned] = useState<Use | null>(null);

  useEffect(() => {
    // Strict Mode runs effects twice in development: ignore the answer of the discarded run.
    let ignore = false;
    Promise.all([fetchUses(residentId), fetchHubs()])
      .then(([uses, hubs]) => {
        if (ignore) {
          return;
        }
        const use = uses.find((u) => u.active) ?? null;
        const hub = use === null ? undefined : hubs.find((h) => h.id === use.hubId);
        setLoad({
          status: 'loaded',
          use,
          hubName: hub?.name ?? (use === null ? '' : `hub ${use.hubId}`),
        });
      })
      .catch((e: Error) => {
        if (!ignore) {
          setLoad({ status: 'error', message: e.message });
        }
      });
    return () => {
      ignore = true;
    };
  }, [residentId]);

  if (load.status === 'loading') {
    return <p>A carregar a utilização…</p>;
  }
  if (load.status === 'error') {
    return <p role="alert">Não foi possível carregar a utilização: {load.message}</p>;
  }

  const confirmation = returned && <p role="status">{describeReturn(returned)}</p>;
  const { use, hubName } = load;
  if (use === null) {
    return (
      <>
        {confirmation}
        <p>Não tem nenhuma utilização em curso.</p>
        <p>
          <Link to="/levantar">Levantar</Link>
        </p>
      </>
    );
  }

  async function giveBack(current: Use) {
    setBusy(true);
    setError(null);
    try {
      const ended = await returnScooter(current.id, current.hubId);
      setReturned(ended);
      setLoad({ status: 'loaded', use: null, hubName: '' });
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Não foi possível devolver a trotinete');
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <dl>
        <dt>Trotinete</dt>
        <dd>{use.scooterCode}</dd>
        <dt>Hub</dt>
        <dd>{hubName}</dd>
        <dt>Início</dt>
        <dd>{formatTime(use.startedAt)}</dd>
        <dt>Fim previsto</dt>
        <dd>{formatTime(use.expectedEndAt)}</dd>
        <dt>Pago</dt>
        <dd>{formatEuros(use.amountPaidCents)}</dd>
      </dl>
      <button type="button" disabled={busy} onClick={() => void giveBack(use)}>
        Devolver no {hubName}
      </button>
      {error && <p role="alert">{error}</p>}
    </>
  );
}
