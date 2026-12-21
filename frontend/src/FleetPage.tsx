import { useCallback, useEffect, useState, type FormEvent } from 'react';
import {
  addScooter,
  fetchFranchiseHubs,
  fetchSubfleets,
  fetchTransfers,
  registerHub,
  transferScooter,
  type FleetHub,
  type ScooterTransfer,
  type Subfleet,
} from './api';
import { CreateSubfleet } from './CreateSubfleet';
import type { Feedback } from './feedback';
import { InviteManager } from './InviteManager';
import { JoinLinkPanel } from './JoinLinkPanel';
import { describeSchedule } from './schedule';
import { STATUS_LABEL } from './scooterStatus';

type Load = { status: 'loading' } | { status: 'error'; message: string } | { status: 'loaded' };

interface History {
  scooterCode: string;
  transfers: ScooterTransfer[];
}

const EMPTY_HUB = { name: '', block: '', capacity: '4', latitude: '', longitude: '' };

/** An empty field is left out of the request; the backend asks for both coordinates or none. */
const coordinate = (value: string) => (value.trim() === '' ? undefined : Number(value));

/**
 * US10 and US11 (UC8): the franchisee creates subfleets and manages their join links, registers hubs and
 * scooters and transfers scooters within the city.
 */
export function FleetPage({ franchiseId }: { franchiseId: number }) {
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const [subfleets, setSubfleets] = useState<Subfleet[]>([]);
  const [subfleetId, setSubfleetId] = useState<number | null>(null);
  const [hubs, setHubs] = useState<FleetHub[]>([]);
  const [newHub, setNewHub] = useState(EMPTY_HUB);
  const [scooterId, setScooterId] = useState('');
  const [targetHubId, setTargetHubId] = useState('');
  const [history, setHistory] = useState<History | null>(null);
  const [feedback, setFeedback] = useState<Feedback>(null);

  const showError = (action: string) => (error: Error) =>
    setFeedback({ kind: 'error', message: `Não foi possível ${action}: ${error.message}` });

  const reloadHubs = useCallback((id: number) => fetchFranchiseHubs(id).then(setHubs), []);

  useEffect(() => {
    // A stale response (e.g. Strict Mode's second run in development) must not reset the chosen subfleet.
    let ignore = false;
    Promise.all([fetchSubfleets(franchiseId), fetchFranchiseHubs(franchiseId)])
      .then(([loadedSubfleets, loadedHubs]) => {
        if (ignore) {
          return;
        }
        setHubs(loadedHubs);
        setSubfleets(loadedSubfleets);
        setSubfleetId(loadedSubfleets.length > 0 ? loadedSubfleets[0].id : null);
        setLoad({ status: 'loaded' });
      })
      .catch((error: Error) => {
        if (!ignore) {
          setLoad({ status: 'error', message: error.message });
        }
      });
    return () => {
      ignore = true;
    };
  }, [franchiseId]);

  if (load.status === 'loading') {
    return <p>A carregar a frota…</p>;
  }
  if (load.status === 'error') {
    return <p role="alert">Não foi possível carregar a frota: {load.message}</p>;
  }

  const chosen = subfleets.find((subfleet) => subfleet.id === subfleetId);
  const subfleetHubs = hubs.filter((hub) => hub.subfleetId === subfleetId);
  const subfleetScooters = subfleetHubs.flatMap((hub) => hub.scooters);
  const scooterHubId = hubs.find((hub) => hub.scooters.some((s) => String(s.id) === scooterId))?.id;
  const destinations = hubs.filter((hub) => hub.id !== scooterHubId);

  function chooseSubfleet(id: number) {
    setSubfleetId(id);
    setScooterId('');
    setTargetHubId('');
    setHistory(null);
    setFeedback(null);
  }

  function addSubfleet(created: Subfleet) {
    setSubfleets(
      [...subfleets, created].sort((one, other) => one.name.localeCompare(other.name, 'pt')),
    );
    chooseSubfleet(created.id);
    setFeedback({ kind: 'done', message: `Subfrota criada: ${created.name}` });
  }

  async function showHistory(id: string) {
    setScooterId(id);
    setTargetHubId('');
    const scooter = subfleetScooters.find((s) => String(s.id) === id);
    if (!scooter) {
      setHistory(null);
      return;
    }
    const transfers = await fetchTransfers(scooter.id);
    setHistory({ scooterCode: scooter.code, transfers });
  }

  async function submitHub(event: FormEvent) {
    event.preventDefault();
    if (subfleetId === null) {
      return;
    }
    setFeedback(null);
    try {
      const hub = await registerHub(subfleetId, {
        name: newHub.name,
        block: newHub.block,
        capacity: Number(newHub.capacity),
        latitude: coordinate(newHub.latitude),
        longitude: coordinate(newHub.longitude),
      });
      setNewHub(EMPTY_HUB);
      await reloadHubs(franchiseId);
      setFeedback({ kind: 'done', message: `Hub registado: ${hub.name}` });
    } catch (error) {
      showError('registar o hub')(error as Error);
    }
  }

  async function addScooterTo(hub: FleetHub) {
    setFeedback(null);
    try {
      const scooter = await addScooter(hub.id);
      await reloadHubs(franchiseId);
      setFeedback({ kind: 'done', message: `Trotinete ${scooter.code} adicionada ao ${hub.name}` });
    } catch (error) {
      showError('adicionar a trotinete')(error as Error);
    }
  }

  async function submitTransfer(event: FormEvent) {
    event.preventDefault();
    if (scooterId === '' || targetHubId === '') {
      return;
    }
    setFeedback(null);
    try {
      const transfer = await transferScooter(Number(scooterId), Number(targetHubId));
      const transfers = await fetchTransfers(transfer.scooterId);
      await reloadHubs(franchiseId);
      setScooterId('');
      setTargetHubId('');
      setHistory({ scooterCode: transfer.scooterCode, transfers });
      setFeedback({
        kind: 'done',
        message: `${transfer.scooterCode} transferida para ${transfer.toHubName}`,
      });
    } catch (error) {
      showError('transferir a trotinete')(error as Error);
    }
  }

  return (
    <>
      {chosen && (
        <p>
          <label htmlFor="subfleet">Subfrota</label>{' '}
          <select
            id="subfleet"
            value={subfleetId ?? ''}
            onChange={(e) => chooseSubfleet(Number(e.target.value))}
          >
            {subfleets.map((subfleet) => (
              <option key={subfleet.id} value={subfleet.id}>
                {subfleet.name}
              </option>
            ))}
          </select>
        </p>
      )}

      {feedback?.kind === 'done' && <p role="status">{feedback.message}</p>}
      {feedback?.kind === 'error' && <p role="alert">{feedback.message}</p>}

      {!chosen && (
        <p>
          Esta franquia ainda não tem subfrotas. Crie a primeira para registar hubs e trotinetes e
          convidar o gestor.
        </p>
      )}

      {chosen && (
        <>
          <JoinLinkPanel key={chosen.id} subfleet={chosen} onFeedback={setFeedback} />

          <h3>Hubs da subfrota</h3>
          {subfleetHubs.length === 0 && <p>Esta subfrota ainda não tem hubs.</p>}
          {subfleetHubs.map((hub) => (
            <section key={hub.id} aria-label={hub.name}>
              <h4>{hub.name}</h4>
              <p>
                Bloco {hub.block} · {hub.scooters.length} de {hub.capacity} lugares ocupados ·{' '}
                {describeSchedule(hub)}
              </p>
              <p>
                {hub.latitude !== null && hub.longitude !== null
                  ? `No mapa em ${hub.latitude}, ${hub.longitude}`
                  : 'Fora do mapa: sem alertas de roubo para as suas trotinetes'}
              </p>
              {hub.scooters.length === 0 ? (
                <p>Sem trotinetes.</p>
              ) : (
                <ul aria-label={`Trotinetes do ${hub.name}`}>
                  {hub.scooters.map((scooter) => (
                    <li key={scooter.id}>
                      {scooter.code} ({STATUS_LABEL[scooter.status]})
                    </li>
                  ))}
                </ul>
              )}
              <button type="button" onClick={() => addScooterTo(hub)}>
                Adicionar trotinete
              </button>
            </section>
          ))}

          <InviteManager subfleets={subfleets} />

          <h3>Registar hub</h3>
          <form onSubmit={submitHub}>
            <label htmlFor="hub-name">Nome do hub</label>{' '}
            <input
              id="hub-name"
              required
              maxLength={100}
              value={newHub.name}
              onChange={(e) => setNewHub({ ...newHub, name: e.target.value })}
            />{' '}
            <label htmlFor="hub-block">Bloco</label>{' '}
            <input
              id="hub-block"
              required
              maxLength={50}
              value={newHub.block}
              onChange={(e) => setNewHub({ ...newHub, block: e.target.value })}
            />{' '}
            <label htmlFor="hub-capacity">Capacidade</label>{' '}
            <input
              id="hub-capacity"
              type="number"
              min={0}
              max={50}
              required
              value={newHub.capacity}
              onChange={(e) => setNewHub({ ...newHub, capacity: e.target.value })}
            />{' '}
            <label htmlFor="hub-latitude">Latitude</label>{' '}
            <input
              id="hub-latitude"
              type="number"
              step="any"
              min={-90}
              max={90}
              value={newHub.latitude}
              onChange={(e) => setNewHub({ ...newHub, latitude: e.target.value })}
            />{' '}
            <label htmlFor="hub-longitude">Longitude</label>{' '}
            <input
              id="hub-longitude"
              type="number"
              step="any"
              min={-180}
              max={180}
              value={newHub.longitude}
              onChange={(e) => setNewHub({ ...newHub, longitude: e.target.value })}
            />{' '}
            <button type="submit">Registar hub</button>
            <p>
              <small>
                O hub novo fica sempre aberto até o gestor da residência definir o horário.
              </small>
            </p>
            <p>
              <small>
                Com a latitude e a longitude, o hub aparece no mapa e as suas trotinetes geram
                alertas de possível roubo quando se afastam mais de 50 m. Indique as duas ou
                nenhuma.
              </small>
            </p>
          </form>

          <h3>Transferir trotinete</h3>
          <form onSubmit={submitTransfer}>
            <label htmlFor="scooter">Trotinete</label>{' '}
            <select
              id="scooter"
              value={scooterId}
              onChange={(e) => showHistory(e.target.value).catch(showError('ver o histórico'))}
            >
              <option value="">Escolha uma trotinete</option>
              {subfleetScooters.map((scooter) => (
                <option key={scooter.id} value={scooter.id}>
                  {scooter.code}
                </option>
              ))}
            </select>{' '}
            <label htmlFor="target-hub">Hub de destino</label>{' '}
            <select
              id="target-hub"
              value={targetHubId}
              onChange={(e) => setTargetHubId(e.target.value)}
            >
              <option value="">Escolha um hub</option>
              {destinations.map((hub) => (
                <option key={hub.id} value={hub.id}>
                  {hub.name} ({hub.subfleetName})
                </option>
              ))}
            </select>{' '}
            <button type="submit" disabled={scooterId === '' || targetHubId === ''}>
              Transferir
            </button>
            <p>
              <small>
                Só para hubs da mesma franquia (BR1), com lugar livre; só se transferem trotinetes
                disponíveis.
              </small>
            </p>
          </form>

          {history && (
            <>
              <h4>Histórico de transferências de {history.scooterCode}</h4>
              {history.transfers.length === 0 ? (
                <p>Ainda não foi transferida.</p>
              ) : (
                <ul aria-label="Histórico de transferências">
                  {history.transfers.map((transfer) => (
                    <li key={transfer.id}>
                      {transfer.fromHubName} → {transfer.toHubName} (
                      {new Date(transfer.transferredAt).toLocaleString('pt-PT')})
                    </li>
                  ))}
                </ul>
              )}
            </>
          )}
        </>
      )}

      <CreateSubfleet franchiseId={franchiseId} onCreated={addSubfleet} onFeedback={setFeedback} />
    </>
  );
}
