import { useCallback, useEffect, useState, type FormEvent } from 'react';
import {
  fetchFranchises,
  fetchIndicators,
  type Franchise,
  type FranchiseIndicators,
  type SubfleetIndicators,
} from './api';

type Load =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'loaded'; franchises: Franchise[] };

interface Period {
  from?: string;
  to?: string;
}

/** "2026-11-01" as 01/11/2026. */
function formatDay(day: string): string {
  const [year, month, date] = day.split('-');
  return `${date}/${month}/${year}`;
}

/** 280 cents as 2,80 €. */
function formatEuros(cents: number): string {
  return `${Math.floor(cents / 100)},${String(cents % 100).padStart(2, '0')} €`;
}

/** With one decimal; a subfleet without scooters has no such number. */
function usesPerScooter(uses: number, scooters: number): string {
  return scooters === 0 ? '—' : (uses / scooters).toFixed(1).replace('.', ',');
}

function total(subfleets: SubfleetIndicators[]): SubfleetIndicators {
  return subfleets.reduce(
    (sum, subfleet) => ({
      ...sum,
      scooters: sum.scooters + subfleet.scooters,
      uses: sum.uses + subfleet.uses,
      usedMinutes: sum.usedMinutes + subfleet.usedMinutes,
      revenueCents: sum.revenueCents + subfleet.revenueCents,
      finesPaidCents: sum.finesPaidCents + subfleet.finesPaidCents,
      finesOwedCents: sum.finesOwedCents + subfleet.finesOwedCents,
      refusedForLackOfScooters: sum.refusedForLackOfScooters + subfleet.refusedForLackOfScooters,
    }),
    {
      subfleetId: 0,
      subfleetName: 'Total',
      scooters: 0,
      uses: 0,
      usedMinutes: 0,
      revenueCents: 0,
      finesPaidCents: 0,
      finesOwedCents: 0,
      refusedForLackOfScooters: 0,
    },
  );
}

function IndicatorCells({ indicators }: { indicators: SubfleetIndicators }) {
  return (
    <>
      <th scope="row">{indicators.subfleetName}</th>
      <td>{indicators.scooters}</td>
      <td>{indicators.uses}</td>
      <td>{usesPerScooter(indicators.uses, indicators.scooters)}</td>
      <td>{indicators.usedMinutes}</td>
      <td>{formatEuros(indicators.revenueCents)}</td>
      <td>{formatEuros(indicators.finesPaidCents)}</td>
      <td>{formatEuros(indicators.finesOwedCents)}</td>
      <td>{indicators.refusedForLackOfScooters}</td>
    </>
  );
}

/**
 * US15 (UC7): the franchisee sees the use, revenue, fines and refused pick-ups of each subfleet.
 * With `franchiseId` (the franchisee, BR12) there is no choice of franchise and no franchise list
 * is requested; without it (the franchisor) the franchise is chosen from the list.
 */
export function IndicatorsPage({ franchiseId: ownFranchiseId }: { franchiseId?: number }) {
  const [load, setLoad] = useState<Load>(
    ownFranchiseId === undefined ? { status: 'loading' } : { status: 'loaded', franchises: [] },
  );
  const [franchiseId, setFranchiseId] = useState<number | null>(ownFranchiseId ?? null);
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [indicators, setIndicators] = useState<FranchiseIndicators | null>(null);
  const [error, setError] = useState<string | null>(null);

  const show = useCallback(async (id: number, period: Period = {}) => {
    setFranchiseId(id);
    setError(null);
    try {
      const loaded = await fetchIndicators(id, period);
      setIndicators(loaded);
      setFrom(loaded.from);
      setTo(loaded.to);
    } catch (e) {
      setError((e as Error).message);
    }
  }, []);

  useEffect(() => {
    if (ownFranchiseId !== undefined) {
      fetchIndicators(ownFranchiseId)
        .then((loaded) => {
          setIndicators(loaded);
          setFrom(loaded.from);
          setTo(loaded.to);
        })
        .catch((e: Error) => setError(e.message));
      return;
    }
    fetchFranchises()
      .then(async (franchises) => {
        setLoad({ status: 'loaded', franchises });
        if (franchises.length > 0) {
          await show(franchises[0].id);
        }
      })
      .catch((e: Error) => setLoad({ status: 'error', message: e.message }));
  }, [ownFranchiseId, show]);

  if (load.status === 'loading') {
    return <p>A carregar franquias…</p>;
  }
  if (load.status === 'error') {
    return <p role="alert">Não foi possível carregar as franquias: {load.message}</p>;
  }
  if (ownFranchiseId === undefined && (load.franchises.length === 0 || franchiseId === null)) {
    return <p>Ainda não existem franquias.</p>;
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    if (franchiseId !== null) {
      show(franchiseId, { from, to });
    }
  }

  const shown = indicators?.franchiseId === franchiseId ? indicators : null;

  return (
    <>
      <form onSubmit={submit}>
        {ownFranchiseId === undefined && (
          <>
            <label htmlFor="indicators-franchise">Franquia</label>{' '}
            <select
              id="indicators-franchise"
              value={franchiseId ?? ''}
              onChange={(e) => show(Number(e.target.value), { from, to })}
            >
              {load.franchises.map((franchise) => (
                <option key={franchise.id} value={franchise.id}>
                  {franchise.city}
                </option>
              ))}
            </select>{' '}
          </>
        )}
        <label htmlFor="indicators-from">De</label>{' '}
        <input
          id="indicators-from"
          type="date"
          value={from}
          onChange={(e) => setFrom(e.target.value)}
        />{' '}
        <label htmlFor="indicators-to">Até</label>{' '}
        <input id="indicators-to" type="date" value={to} onChange={(e) => setTo(e.target.value)} />{' '}
        <button type="submit">Ver indicadores</button>
      </form>

      {error !== null && <p role="alert">Não foi possível carregar os indicadores: {error}</p>}

      {shown !== null && shown.subfleets.length === 0 && (
        <p>Esta franquia ainda não tem subfrotas.</p>
      )}
      {shown !== null && shown.subfleets.length > 0 && (
        <table>
          <caption>
            Indicadores de {formatDay(shown.from)} a {formatDay(shown.to)}
          </caption>
          <thead>
            <tr>
              <th scope="col">Subfrota</th>
              <th scope="col">Trotinetes</th>
              <th scope="col">Utilizações</th>
              <th scope="col">Utilizações por trotinete</th>
              <th scope="col">Minutos de uso</th>
              <th scope="col">Receita</th>
              <th scope="col">Coimas pagas</th>
              <th scope="col">Coimas em dívida</th>
              <th scope="col">Pedidos recusados por falta de trotinetes</th>
            </tr>
          </thead>
          <tbody>
            {shown.subfleets.map((subfleet) => (
              <tr key={subfleet.subfleetId}>
                <IndicatorCells indicators={subfleet} />
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr>
              <IndicatorCells indicators={total(shown.subfleets)} />
            </tr>
          </tfoot>
        </table>
      )}

      <p>
        As trotinetes são as que cada subfrota tem agora. Um pedido recusado por falta de trotinetes
        é um levantamento recusado porque a trotinete escolhida já não estava disponível: muitos
        pedidos recusados, ou muitas utilizações por trotinete, mostram onde faltam trotinetes.
      </p>
    </>
  );
}
