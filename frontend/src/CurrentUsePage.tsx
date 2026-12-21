import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { fetchHubs, fetchUses, returnScooter, type Hub, type Use } from './api';
import { formatEuros, formatTime } from './format';

type Load =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'loaded'; use: Use | null; hubs: Hub[] };

/** What the resident is told once the use ended: the delay and the fine, if any (BR8). */
function describeReturn(use: Use): string {
  const late = use.lateMinutes ?? 0;
  const fine = use.fineCents ?? 0;
  if (use.lost) {
    // US12: the use ended because the franchisee declared the scooter lost, not because it is back.
    return `O franqueado deu a trotinete como perdida. Coima por atraso: ${formatEuros(fine)}. Veja a coima por perda no Histórico.`;
  }
  if (fine > 0) {
    return `Trotinete devolvida com ${late} min de atraso. Coima: ${formatEuros(fine)}.`;
  }
  if (late > 0) {
    return `Trotinete devolvida com ${late} min de atraso. Sem coima (só a partir de 10 min).`;
  }
  return 'Trotinete devolvida. Sem coima.';
}

/** US05: how often the use is asked again, so its warnings change without reloading the page. */
const REFRESH_MS = 30_000;

/** US04: more often while the scooter is away, as locking it at the hub ends the use by itself (BR9). */
const AWAITING_LOCK_REFRESH_MS = 5_000;

/**
 * US05 and US09: what the resident is warned about while the use is in progress. The warnings never
 * contradict each other: when the hub closes before the expected end, the deadline is the closing time,
 * not the end; once late, the hub's hours no longer matter (UC6, `Use.reviewHubHours`).
 */
function warningsFor(use: Use, hubName: string): string[] {
  const end = formatTime(use.expectedEndAt);
  const late = use.returnWarning === 'LATE';
  const hubClosesFirst = use.hubClosesBeforeExpectedEnd && !late;
  const warnings: string[] = [];
  if (use.returnWarning === 'ENDS_SOON') {
    warnings.push(
      hubClosesFirst
        ? `O tempo escolhido está a acabar: devolva a trotinete no ${hubName}.`
        : `O tempo escolhido está a acabar: devolva a trotinete no ${hubName} até às ${end}.`,
    );
  }
  if (late) {
    warnings.push(
      `O tempo acabou às ${end}. Devolva a trotinete no ${hubName}: com 10 min de atraso ou mais paga coima.`,
    );
  }
  if (hubClosesFirst) {
    warnings.push(
      `O horário do ${hubName} mudou e o hub fecha antes do fim previsto: devolva a trotinete antes de fechar.`,
    );
  }
  return warnings;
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
        setLoad({ status: 'loaded', use: uses.find((u) => u.active) ?? null, hubs });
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

  // US05: while a use is in progress, ask for it again so its warnings change on their own. A failed
  // refresh keeps what is on screen; the next one tries again.
  const inProgress = load.status === 'loaded' && load.use !== null;
  const useId = load.status === 'loaded' ? load.use?.id : undefined;
  const awaitingLock = load.status === 'loaded' && load.use?.awaitingLock === true;
  useEffect(() => {
    if (!inProgress) {
      return undefined;
    }
    let ignore = false;
    const timer = setInterval(
      () => {
        fetchUses(residentId)
          .then((uses) => {
            if (ignore) {
              return;
            }
            const use = uses.find((u) => u.active) ?? null;
            if (use === null) {
              // The use on screen ended meanwhile: locked at the hub (US04) or declared lost (US12).
              setReturned(uses.find((u) => u.id === useId) ?? null);
            }
            setLoad((current) =>
              current.status === 'loaded' && current.use !== null ? { ...current, use } : current,
            );
          })
          .catch(() => undefined);
      },
      awaitingLock ? AWAITING_LOCK_REFRESH_MS : REFRESH_MS,
    );
    return () => {
      ignore = true;
      clearInterval(timer);
    };
  }, [inProgress, useId, awaitingLock, residentId]);

  if (load.status === 'loading') {
    return <p>A carregar a utilização…</p>;
  }
  if (load.status === 'error') {
    return <p role="alert">Não foi possível carregar a utilização: {load.message}</p>;
  }

  const confirmation = returned && <p role="status">{describeReturn(returned)}</p>;
  const { use, hubs } = load;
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
      setLoad({ status: 'loaded', use: null, hubs });
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Não foi possível devolver a trotinete');
    } finally {
      setBusy(false);
    }
  }

  // The hub of the use on screen now: a refresh may bring another use, at another hub (BR7).
  const hubName = hubs.find((h) => h.id === use.hubId)?.name ?? `hub ${use.hubId}`;
  const warnings = warningsFor(use, hubName);
  return (
    <>
      {/* Always on the page while a use is in progress, so a warning that appears is announced. */}
      <div aria-live="polite">
        {warnings.length > 0 && (
          <section aria-label="Avisos">
            {warnings.map((warning) => (
              <p key={warning}>
                <strong>{warning}</strong>
              </p>
            ))}
          </section>
        )}
      </div>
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
      {use.awaitingLock ? (
        <p>
          Tranque a trotinete no {hubName} para terminar a utilização. Termina sozinha, sem fazer
          mais nada na aplicação.
        </p>
      ) : (
        <button type="button" disabled={busy} onClick={() => void giveBack(use)}>
          Devolver no {hubName}
        </button>
      )}
      {error && <p role="alert">{error}</p>}
    </>
  );
}
