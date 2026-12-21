import { useEffect, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import {
  fetchHubScooters,
  fetchHubTariff,
  startUse,
  type HubTariff,
  type Scooter,
  type Use,
} from './api';
import { formatEuros, formatTime } from './format';
import { describeSchedule } from './schedule';
import { HubSelect, ScooterRadios } from './ScooterChoice';
import { useHubs } from './useHubs';

type HubLoad =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'loaded'; scooters: Scooter[]; tariff: HubTariff };

/** US03 (UC2): the resident picks a free scooter at a hub of their residence and pays up front. */
export function PickUpPage() {
  const hubsLoad = useHubs();
  const [hubId, setHubId] = useState('');
  const [hubLoad, setHubLoad] = useState<HubLoad>({ status: 'loading' });
  const [scooterId, setScooterId] = useState('');
  const [duration, setDuration] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [started, setStarted] = useState<Use | null>(null);

  useEffect(() => {
    if (hubId === '') {
      return;
    }
    // A late answer for a hub chosen before must not replace the hub chosen now.
    let ignore = false;
    Promise.all([fetchHubScooters(Number(hubId)), fetchHubTariff(Number(hubId))])
      .then(([scooters, tariff]) => {
        if (ignore) {
          return;
        }
        setHubLoad({ status: 'loaded', scooters, tariff });
        setDuration(String(tariff.minDurationMinutes));
      })
      .catch((e: Error) => {
        if (!ignore) {
          setHubLoad({ status: 'error', message: e.message });
        }
      });
    return () => {
      ignore = true;
    };
  }, [hubId]);

  if (started !== null) {
    return (
      <>
        <p role="status">
          Utilização iniciada: trotinete {started.scooterCode} até{' '}
          {formatTime(started.expectedEndAt)}. Pagou {formatEuros(started.amountPaidCents)}.
        </p>
        <p>
          <Link to="/utilizacao">Ver utilização em curso</Link>
        </p>
      </>
    );
  }
  if (hubsLoad.status === 'loading') {
    return <p>A carregar hubs…</p>;
  }
  if (hubsLoad.status === 'error') {
    return <p role="alert">Não foi possível carregar os hubs: {hubsLoad.message}</p>;
  }
  if (hubsLoad.hubs.length === 0) {
    return <p>A sua residência ainda não tem hubs.</p>;
  }

  const hub = hubsLoad.hubs.find((h) => String(h.id) === hubId);

  function chooseHub(id: string) {
    setHubId(id);
    setHubLoad({ status: 'loading' });
    setScooterId('');
    setError(null);
  }

  return (
    <>
      <HubSelect hubs={hubsLoad.hubs} hubId={hubId} onChoose={chooseHub} />
      {hub && (
        <>
          <p>Horário: {describeSchedule(hub)}</p>
          <HubOffer
            load={hubLoad}
            scooterId={scooterId}
            onScooter={setScooterId}
            duration={duration}
            onDuration={setDuration}
            busy={busy}
            onPay={async (event, durationMinutes) => {
              event.preventDefault();
              setBusy(true);
              setError(null);
              try {
                setStarted(await startUse(Number(scooterId), durationMinutes));
              } catch (e) {
                setError(e instanceof Error ? e.message : 'Não foi possível levantar a trotinete');
              } finally {
                setBusy(false);
              }
            }}
          />
        </>
      )}
      {error && <p role="alert">{error}</p>}
    </>
  );
}

interface HubOfferProps {
  load: HubLoad;
  scooterId: string;
  onScooter(id: string): void;
  duration: string;
  onDuration(value: string): void;
  busy: boolean;
  onPay(event: FormEvent, durationMinutes: number): void;
}

/** The free scooters of the chosen hub, the duration and the price to pay (BR4) and the fine (BR8). */
function HubOffer({
  load,
  scooterId,
  onScooter,
  duration,
  onDuration,
  busy,
  onPay,
}: HubOfferProps) {
  if (load.status === 'loading') {
    return <p>A carregar as trotinetes…</p>;
  }
  if (load.status === 'error') {
    return <p role="alert">Não foi possível carregar o hub: {load.message}</p>;
  }
  const { tariff } = load;
  const free = load.scooters.filter((scooter) => scooter.status === 'AVAILABLE');
  const fine = (
    <p>
      Coima de {formatEuros(tariff.finePerLateMinuteCents)} por minuto a partir de{' '}
      {tariff.fineThresholdMinutes} min de atraso
    </p>
  );
  if (free.length === 0) {
    return (
      <>
        <p>Não há trotinetes livres neste hub.</p>
        {fine}
      </>
    );
  }
  const minutes = Number(duration);
  const validDuration =
    duration !== '' &&
    Number.isInteger(minutes) &&
    minutes >= tariff.minDurationMinutes &&
    minutes <= tariff.maxDurationMinutes;

  return (
    <form onSubmit={(event) => onPay(event, minutes)}>
      <ScooterRadios scooters={free} scooterId={scooterId} onChoose={onScooter} />
      <label>
        Duração (minutos)
        <input
          type="number"
          min={tariff.minDurationMinutes}
          max={tariff.maxDurationMinutes}
          step={1}
          value={duration}
          onChange={(e) => onDuration(e.target.value)}
          required
        />
      </label>
      <p>Preço: {formatEuros(tariff.ratePerMinuteCents)} por minuto</p>
      {validDuration ? (
        <p>Total a pagar: {formatEuros(minutes * tariff.ratePerMinuteCents)}</p>
      ) : (
        <p>
          A duração tem de estar entre {tariff.minDurationMinutes} e {tariff.maxDurationMinutes}{' '}
          minutos.
        </p>
      )}
      {fine}
      <button type="submit" disabled={busy || scooterId === '' || !validDuration}>
        Pagar e levantar
      </button>
    </form>
  );
}
