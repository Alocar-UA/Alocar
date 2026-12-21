import { useEffect, useState, type FormEvent } from 'react';
import { fetchHubScooters, reportFault, type Scooter } from './api';
import type { Feedback } from './feedback';
import { HubSelect, ScooterRadios } from './ScooterChoice';
import { useHubs } from './useHubs';

type ScootersLoad =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'loaded'; scooters: Scooter[] };

/** US07 (UC5): the resident describes what is wrong with an available scooter of the residence. */
export function ReportFaultPage() {
  const hubsLoad = useHubs();
  const [hubId, setHubId] = useState('');
  const [load, setLoad] = useState<ScootersLoad>({ status: 'loading' });
  const [scooterId, setScooterId] = useState('');
  const [description, setDescription] = useState('');
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<Feedback>(null);

  useEffect(() => {
    if (hubId === '') {
      return;
    }
    // A late answer for a hub chosen before must not replace the hub chosen now.
    let ignore = false;
    fetchHubScooters(Number(hubId))
      .then((scooters) => {
        if (!ignore) {
          setLoad({ status: 'loaded', scooters });
        }
      })
      .catch((e: Error) => {
        if (!ignore) {
          setLoad({ status: 'error', message: e.message });
        }
      });
    return () => {
      ignore = true;
    };
  }, [hubId]);

  if (hubsLoad.status === 'loading') {
    return <p>A carregar hubs…</p>;
  }
  if (hubsLoad.status === 'error') {
    return <p role="alert">Não foi possível carregar os hubs: {hubsLoad.message}</p>;
  }
  if (hubsLoad.hubs.length === 0) {
    return <p>A sua residência ainda não tem hubs.</p>;
  }

  function chooseHub(id: string) {
    setHubId(id);
    setLoad({ status: 'loading' });
    setScooterId('');
    setFeedback(null);
  }

  async function submit(event: FormEvent, scooters: Scooter[]) {
    event.preventDefault();
    const scooter = scooters.find((s) => String(s.id) === scooterId);
    if (!scooter) {
      return;
    }
    setBusy(true);
    setFeedback(null);
    try {
      const { scooterStatus } = await reportFault(scooter.id, description.trim());
      // BR11: the scooter is in maintenance now, so it leaves the list of available ones.
      setLoad({
        status: 'loaded',
        scooters: scooters.map((s) => (s === scooter ? { ...s, status: scooterStatus } : s)),
      });
      setScooterId('');
      setDescription('');
      setFeedback({
        kind: 'done',
        message: `Avaria reportada. A trotinete ${scooter.code} está em manutenção e não pode ser levantada até ser reparada.`,
      });
    } catch (e) {
      setFeedback({
        kind: 'error',
        message: `Não foi possível reportar a avaria: ${(e as Error).message}`,
      });
    } finally {
      setBusy(false);
    }
  }

  const available =
    load.status === 'loaded' ? load.scooters.filter((s) => s.status === 'AVAILABLE') : [];

  return (
    <>
      <p>
        Só se reportam avarias de trotinetes disponíveis no hub. Se está a usar a trotinete,
        devolva-a primeiro.
      </p>
      {/* The answer updates the list of this hub, so it cannot change until then. */}
      <HubSelect hubs={hubsLoad.hubs} hubId={hubId} disabled={busy} onChoose={chooseHub} />
      {feedback?.kind === 'done' && <p role="status">{feedback.message}</p>}
      {feedback?.kind === 'error' && <p role="alert">{feedback.message}</p>}
      {hubId !== '' && load.status === 'loading' && <p>A carregar as trotinetes…</p>}
      {load.status === 'error' && (
        <p role="alert">Não foi possível carregar as trotinetes: {load.message}</p>
      )}
      {load.status === 'loaded' && available.length === 0 && (
        <p>Não há trotinetes disponíveis neste hub.</p>
      )}
      {load.status === 'loaded' && available.length > 0 && (
        <form onSubmit={(event) => submit(event, load.scooters)}>
          <ScooterRadios scooters={available} scooterId={scooterId} onChoose={setScooterId} />
          <label>
            O que se passa com a trotinete?
            <textarea
              rows={4}
              maxLength={500}
              required
              value={description}
              onChange={(e) => setDescription(e.target.value)}
            />
          </label>
          <button type="submit" disabled={busy || scooterId === '' || description.trim() === ''}>
            Reportar avaria
          </button>
        </form>
      )}
    </>
  );
}
