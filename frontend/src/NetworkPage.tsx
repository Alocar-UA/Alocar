import { useEffect, useState, type FormEvent } from 'react';
import { fetchNetworkIndicators, type FranchiseTotals, type NetworkIndicators } from './api';
import { formatDay, formatEuros, formatUsesPerScooter } from './format';

function total(franchises: FranchiseTotals[]): FranchiseTotals {
  return franchises.reduce(
    (sum, franchise) => ({
      ...sum,
      subfleets: sum.subfleets + franchise.subfleets,
      scooters: sum.scooters + franchise.scooters,
      uses: sum.uses + franchise.uses,
      usedMinutes: sum.usedMinutes + franchise.usedMinutes,
      revenueCents: sum.revenueCents + franchise.revenueCents,
      finesPaidCents: sum.finesPaidCents + franchise.finesPaidCents,
      finesOwedCents: sum.finesOwedCents + franchise.finesOwedCents,
      refusedForLackOfScooters: sum.refusedForLackOfScooters + franchise.refusedForLackOfScooters,
    }),
    {
      franchiseId: 0,
      city: 'Rede',
      subfleets: 0,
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

function FranchiseCells({ franchise }: { franchise: FranchiseTotals }) {
  return (
    <>
      <th scope="row">{franchise.city}</th>
      <td>{franchise.subfleets}</td>
      <td>{franchise.scooters}</td>
      <td>{franchise.uses}</td>
      <td>{formatUsesPerScooter(franchise.uses, franchise.scooters)}</td>
      <td>{franchise.usedMinutes}</td>
      <td>{formatEuros(franchise.revenueCents)}</td>
      <td>{formatEuros(franchise.finesPaidCents)}</td>
      <td>{formatEuros(franchise.finesOwedCents)}</td>
      <td>{franchise.refusedForLackOfScooters}</td>
    </>
  );
}

/**
 * US17 (UC7): the franchisor compares the franchises of the network side by side, each the sum of
 * its subfleets (US15), for a period. Only the franchisor reaches this page (BR12).
 */
export function NetworkPage() {
  const [network, setNetwork] = useState<NetworkIndicators | null>(null);
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [error, setError] = useState<string | null>(null);

  function shown(loaded: NetworkIndicators) {
    setNetwork(loaded);
    setFrom(loaded.from);
    setTo(loaded.to);
  }

  useEffect(() => {
    // Strict Mode runs effects twice in development: ignore the answer of the discarded run.
    let ignore = false;
    fetchNetworkIndicators()
      .then((loaded) => {
        if (!ignore) {
          shown(loaded);
        }
      })
      .catch((e: Error) => {
        if (!ignore) {
          setError(e.message);
        }
      });
    return () => {
      ignore = true;
    };
  }, []);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    try {
      shown(await fetchNetworkIndicators({ from, to }));
    } catch (e) {
      setError((e as Error).message);
    }
  }

  return (
    <>
      <form onSubmit={submit}>
        <label htmlFor="network-from">De</label>{' '}
        <input
          id="network-from"
          type="date"
          value={from}
          onChange={(e) => setFrom(e.target.value)}
        />{' '}
        <label htmlFor="network-to">Até</label>{' '}
        <input id="network-to" type="date" value={to} onChange={(e) => setTo(e.target.value)} />{' '}
        <button type="submit">Ver indicadores</button>
      </form>

      {error !== null && <p role="alert">Não foi possível carregar os indicadores: {error}</p>}

      {network !== null && network.franchises.length === 0 && <p>Ainda não existem franquias.</p>}
      {network !== null && network.franchises.length > 0 && (
        <table>
          <caption>
            Indicadores da rede de {formatDay(network.from)} a {formatDay(network.to)}
          </caption>
          <thead>
            <tr>
              <th scope="col">Franquia</th>
              <th scope="col">Subfrotas</th>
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
            {network.franchises.map((franchise) => (
              <tr key={franchise.franchiseId}>
                <FranchiseCells franchise={franchise} />
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr>
              <FranchiseCells franchise={total(network.franchises)} />
            </tr>
          </tfoot>
        </table>
      )}

      <p>
        Cada franquia soma as suas subfrotas; as subfrotas e as trotinetes são as que tem agora. Os
        detalhes de uma franquia, por subfrota, estão em «Indicadores».
      </p>
    </>
  );
}
