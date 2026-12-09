import 'leaflet/dist/leaflet.css';
import { useEffect, useState } from 'react';
import { Circle, CircleMarker, MapContainer, Popup, TileLayer } from 'react-leaflet';
import {
  closeAlert,
  fetchFranchiseAlerts,
  fetchFranchiseHubs,
  fetchFranchisePositions,
  fetchHubs,
  fetchSubfleetAlerts,
  fetchSubfleetPositions,
  openAlertTicket,
  type AlertAction,
  type ScooterAlert,
  type ScooterPosition,
  type ScooterStatus,
} from './api';
import { STATUS_LABEL } from './scooterStatus';

/** The screen asks for the positions this often (BR9: readings every 5 s; SLO4: seen within 15 s). */
const REFRESH_MS = 5000;
/** BR10 (revised): a scooter further than this from its hub may have been stolen. */
const HUB_RADIUS_METERS = 50;

const STATUS_COLOR: Record<ScooterStatus, string> = {
  AVAILABLE: 'green',
  IN_USE: 'blue',
  MAINTENANCE: 'orange',
  POSSIBLE_THEFT: 'red',
  RETIRED: 'gray',
};

/** The franchisee's franchise or the manager's residence (BR12). */
type Scope =
  { franchiseId: number; subfleetId?: never } | { subfleetId: number; franchiseId?: never };

interface HubOnMap {
  id: number;
  name: string;
  at: [number, number];
}

type Load =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'loaded'; hubs: HubOnMap[]; live: Live };

/** What the screen asks for every 5 s. */
interface Live {
  positions: ScooterPosition[];
  alerts: ScooterAlert[];
}

type Feedback = { kind: 'done'; message: string } | { kind: 'error'; message: string } | null;

const DONE: Record<AlertAction | 'ticket', (code: string) => string> = {
  recovery: (code) => `${code} recuperada: está disponível outra vez`,
  loss: (code) => `${code} dada como perdida: saiu da frota`,
  dismissal: (code) => `Alerta da ${code} descartado`,
  ticket: (code) => `Ticket de manutenção aberto para a ${code}`,
};

function describeAlert(alert: ScooterAlert): string {
  return alert.kind === 'THEFT'
    ? 'Possível roubo: fora da área do hub'
    : `Excesso de velocidade: ${alert.speedKmh} km/h`;
}

const formatTime = (iso: string) => new Date(iso).toLocaleTimeString('pt-PT');
const formatDate = (iso: string) => new Date(iso).toLocaleString('pt-PT');

function located(position: ScooterPosition): position is ScooterPosition & {
  latitude: number;
  longitude: number;
} {
  return position.latitude !== null && position.longitude !== null;
}

async function hubsOnMap(scope: Scope): Promise<HubOnMap[]> {
  const hubs =
    scope.franchiseId !== undefined
      ? await fetchFranchiseHubs(scope.franchiseId)
      : await fetchHubs();
  return hubs.flatMap((hub) =>
    hub.latitude != null && hub.longitude != null
      ? [{ id: hub.id, name: hub.name, at: [hub.latitude, hub.longitude] as [number, number] }]
      : [],
  );
}

/** Where the map opens: the middle of the hubs, else the first scooter seen, else mainland Portugal. */
function centreOf(
  hubs: HubOnMap[],
  positions: ScooterPosition[],
): { at: [number, number]; zoom: number } {
  if (hubs.length > 0) {
    const latitude = hubs.reduce((sum, hub) => sum + hub.at[0], 0) / hubs.length;
    const longitude = hubs.reduce((sum, hub) => sum + hub.at[1], 0) / hubs.length;
    return { at: [latitude, longitude], zoom: 16 };
  }
  const seen = positions.find(located);
  return seen ? { at: [seen.latitude, seen.longitude], zoom: 16 } : { at: [39.5, -8.0], zoom: 7 };
}

function fetchLive(scope: Scope): Promise<Live> {
  const [positions, alerts] =
    scope.franchiseId !== undefined
      ? [fetchFranchisePositions(scope.franchiseId), fetchFranchiseAlerts(scope.franchiseId)]
      : [fetchSubfleetPositions(scope.subfleetId), fetchSubfleetAlerts(scope.subfleetId)];
  return Promise.all([positions, alerts]).then(([p, a]) => ({ positions: p, alerts: a }));
}

/**
 * US12 (UC10, BR9, BR10): the live map of the franchise for the franchisee, or of one residence for
 * its manager (BR12). It asks for the last positions and the open alerts every 5 s; each hub on the
 * map shows its 50 m area. Only the franchisee acts on the alerts.
 */
export function MapPage({ franchiseId, subfleetId }: Scope) {
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const [refreshError, setRefreshError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<Feedback>(null);
  const [acting, setActing] = useState<number | null>(null);
  const canAct = franchiseId !== undefined;

  useEffect(() => {
    // A late answer for an earlier scope, or after the page closed, must not be shown.
    let ignore = false;
    const scope: Scope = franchiseId !== undefined ? { franchiseId } : { subfleetId: subfleetId! };

    Promise.all([hubsOnMap(scope), fetchLive(scope)])
      .then(([hubs, live]) => {
        if (!ignore) setLoad({ status: 'loaded', hubs, live });
      })
      .catch((error: Error) => {
        if (!ignore) setLoad({ status: 'error', message: error.message });
      });

    const timer = setInterval(() => {
      fetchLive(scope)
        .then((live) => {
          if (ignore) return;
          setLoad((current) => (current.status === 'loaded' ? { ...current, live } : current));
          setRefreshError(null);
        })
        .catch((error: Error) => {
          if (!ignore) setRefreshError(error.message);
        });
    }, REFRESH_MS);
    return () => {
      ignore = true;
      clearInterval(timer);
    };
  }, [franchiseId, subfleetId]);

  if (load.status === 'loading') {
    return <p>A carregar o mapa…</p>;
  }
  if (load.status === 'error') {
    return <p role="alert">Não foi possível carregar o mapa: {load.message}</p>;
  }

  async function act(alert: ScooterAlert, action: AlertAction | 'ticket') {
    setFeedback(null);
    setActing(alert.id);
    try {
      await (action === 'ticket' ? openAlertTicket(alert.id) : closeAlert(alert.id, action));
      // The alert is closed; the scooter's new state comes with the next refresh.
      setLoad((current) =>
        current.status === 'loaded'
          ? {
              ...current,
              live: {
                ...current.live,
                alerts: current.live.alerts.filter((a) => a.id !== alert.id),
              },
            }
          : current,
      );
      setFeedback({ kind: 'done', message: DONE[action](alert.scooterCode) });
    } catch (error) {
      setFeedback({
        kind: 'error',
        message: `Não foi possível tratar o alerta: ${(error as Error).message}`,
      });
    } finally {
      setActing(null);
    }
  }

  const { hubs } = load;
  const { positions, alerts } = load.live;
  const centre = centreOf(hubs, positions);
  return (
    <>
      {refreshError && (
        <p role="alert">
          Não foi possível atualizar o mapa: {refreshError}. Mostram-se as últimas posições
          conhecidas.
        </p>
      )}
      {feedback?.kind === 'done' && <p role="status">{feedback.message}</p>}
      {feedback?.kind === 'error' && <p role="alert">{feedback.message}</p>}
      <MapContainer center={centre.at} zoom={centre.zoom} style={{ height: '450px' }}>
        <TileLayer
          attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
          url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
        />
        {hubs.map((hub) => (
          <Circle key={hub.id} center={hub.at} radius={HUB_RADIUS_METERS} />
        ))}
        {positions.filter(located).map((scooter) => (
          <CircleMarker
            key={scooter.scooterId}
            center={[scooter.latitude, scooter.longitude]}
            radius={8}
            pathOptions={{ color: STATUS_COLOR[scooter.status] }}
          >
            <Popup>
              {scooter.scooterCode} · {STATUS_LABEL[scooter.status]} · {scooter.speedKmh ?? 0} km/h
              {scooter.recordedAt && ` · ${formatTime(scooter.recordedAt)}`}
            </Popup>
          </CircleMarker>
        ))}
      </MapContainer>
      <p>
        <small>
          Atualiza de 5 em 5 segundos. O círculo à volta de cada hub marca os {HUB_RADIUS_METERS} m:
          uma trotinete disponível fora dele passa a possível roubo.
        </small>
      </p>

      <h3>Alertas</h3>
      {alerts.length === 0 ? (
        <p>Não há alertas abertos.</p>
      ) : (
        <table aria-label="Alertas abertos">
          <thead>
            <tr>
              <th scope="col">Trotinete</th>
              <th scope="col">Alerta</th>
              <th scope="col">Hub</th>
              <th scope="col">Aberto em</th>
              {canAct && <th scope="col">Ações</th>}
            </tr>
          </thead>
          <tbody>
            {alerts.map((alert) => (
              <tr key={alert.id}>
                <th scope="row">{alert.scooterCode}</th>
                <td>{describeAlert(alert)}</td>
                <td>{alert.hubName}</td>
                <td>{formatDate(alert.openedAt)}</td>
                {canAct && (
                  <td>
                    {alert.kind === 'THEFT' ? (
                      <>
                        <button
                          type="button"
                          disabled={acting !== null}
                          onClick={() => act(alert, 'recovery')}
                        >
                          Recuperada
                        </button>{' '}
                        <button
                          type="button"
                          disabled={acting !== null}
                          onClick={() => act(alert, 'loss')}
                        >
                          Perdida
                        </button>
                      </>
                    ) : (
                      <>
                        <button
                          type="button"
                          disabled={acting !== null}
                          onClick={() => act(alert, 'dismissal')}
                        >
                          Descartar
                        </button>{' '}
                        <button
                          type="button"
                          disabled={acting !== null}
                          onClick={() => act(alert, 'ticket')}
                        >
                          Abrir ticket
                        </button>
                      </>
                    )}
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      )}
      <p>
        <small>
          {canAct
            ? 'Possível roubo: «Recuperada» volta a pôr a trotinete disponível, «Perdida» tira-a da frota; se voltar ao hub, o alerta fecha sozinho. Excesso de velocidade: descarte o alerta ou abra um ticket de manutenção.'
            : 'O franqueado trata os alertas; aqui só se consultam.'}
        </small>
      </p>

      <h3>Trotinetes</h3>
      <table aria-label="Trotinetes da frota">
        <thead>
          <tr>
            <th scope="col">Trotinete</th>
            <th scope="col">Estado</th>
            <th scope="col">Hub</th>
            <th scope="col">Velocidade</th>
            <th scope="col">Última leitura</th>
          </tr>
        </thead>
        <tbody>
          {positions.map((scooter) => (
            <tr key={scooter.scooterId}>
              <th scope="row">{scooter.scooterCode}</th>
              <td>{STATUS_LABEL[scooter.status]}</td>
              <td>{scooter.hubName}</td>
              <td>{scooter.speedKmh === null ? '—' : `${scooter.speedKmh} km/h`}</td>
              <td>{scooter.recordedAt ? formatTime(scooter.recordedAt) : 'Sem leituras'}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  );
}
