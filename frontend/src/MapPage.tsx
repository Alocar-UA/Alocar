import 'leaflet/dist/leaflet.css';
import { useEffect, useState } from 'react';
import { Circle, CircleMarker, MapContainer, Polyline, Popup, TileLayer } from 'react-leaflet';
import {
  closeAlert,
  declareUseLost,
  fetchAlertRoute,
  fetchFranchiseAlerts,
  fetchFranchiseHubs,
  fetchFranchiseOverdueUses,
  fetchFranchisePositions,
  fetchHubs,
  fetchSubfleetAlerts,
  fetchSubfleetOverdueUses,
  fetchSubfleetPositions,
  openAlertTicket,
  returnLostScooter,
  waiveLossFine,
  type AlertAction,
  type OverdueUse,
  type RoutePoint,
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
  overdue: OverdueUse[];
}

type Feedback = { kind: 'done'; message: string } | { kind: 'error'; message: string } | null;

const DONE: Record<AlertAction | 'ticket', (code: string) => string> = {
  recovery: (code) => `${code} recuperada: está disponível outra vez`,
  loss: (code) => `${code} dada como perdida: saiu da frota`,
  dismissal: (code) => `Alerta da ${code} descartado`,
  ticket: (code) => `Ticket de manutenção aberto para a ${code}`,
};

/** BR11: a scooter that comes back with an open ticket is repaired before it is available. */
const IN_MAINTENANCE = 'está em manutenção, com um ticket aberto';

const formatDelay = (minutes: number) => `${Math.floor(minutes / 60)} h ${minutes % 60} min`;

/** What became of a lost scooter that is back at its hub. */
const stateOf = (use: OverdueUse) =>
  use.scooterStatus === 'MAINTENANCE' ? IN_MAINTENANCE : 'está disponível';

/** Where a scooter that was not returned stands: late, lost, or (SCRUM-1019) waiting for a place. */
function situationOf(use: OverdueUse): string {
  if (use.lostAt === null) {
    return 'Não devolvida';
  }
  return use.lossFineWaived
    ? 'Coima perdoada; à espera de lugar no hub'
    : `Perdida; a coima pode ser perdoada até ${formatDate(use.lossFineWaivableUntil!)}`;
}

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

/** Close enough to tell the scooters of one hub apart. */
const CLOSE_ZOOM = 17;

/**
 * Where the map opens: on every hub and every scooter seen; close on the only place it knows; on
 * mainland Portugal when it knows none.
 */
function viewOf(
  hubs: HubOnMap[],
  positions: ScooterPosition[],
): { bounds: [number, number][] } | { center: [number, number]; zoom: number } {
  const places = [
    ...hubs.map((hub) => hub.at),
    ...positions.filter(located).map((p) => [p.latitude, p.longitude] as [number, number]),
  ];
  if (places.length === 0) {
    return { center: [39.5, -8.0], zoom: 7 };
  }
  return places.length === 1 ? { center: places[0], zoom: CLOSE_ZOOM } : { bounds: places };
}

function fetchLive(scope: Scope): Promise<Live> {
  const id = scope.franchiseId ?? scope.subfleetId;
  const franchise = scope.franchiseId !== undefined;
  return Promise.all([
    franchise ? fetchFranchisePositions(id) : fetchSubfleetPositions(id),
    franchise ? fetchFranchiseAlerts(id) : fetchSubfleetAlerts(id),
    franchise ? fetchFranchiseOverdueUses(id) : fetchSubfleetOverdueUses(id),
  ]).then(([positions, alerts, overdue]) => ({ positions, alerts, overdue }));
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
  /** The THEFT alert whose route is drawn (franchisee only), and that route. */
  const [followed, setFollowed] = useState<ScooterAlert | null>(null);
  const [route, setRoute] = useState<RoutePoint[] | null>(null);
  const [routeError, setRouteError] = useState<string | null>(null);
  /** Shows the route of a THEFT alert, or hides it (null); a new route starts empty. */
  function follow(alert: ScooterAlert | null) {
    setFollowed(alert);
    setRoute(null);
    setRouteError(null);
  }
  /** The alert or use being acted on, so its buttons wait for the answer. */
  const [acting, setActing] = useState<string | null>(null);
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

  useEffect(() => {
    // The route follows the scooter while it is shown, as the map does.
    if (followed === null) {
      return;
    }
    let ignore = false;
    const loadRoute = () =>
      fetchAlertRoute(followed.id)
        .then((points) => {
          if (ignore) return;
          setRoute(points);
          setRouteError(null);
        })
        .catch((error: Error) => {
          if (!ignore) setRouteError(error.message);
        });
    loadRoute();
    const timer = setInterval(loadRoute, REFRESH_MS);
    return () => {
      ignore = true;
      clearInterval(timer);
    };
  }, [followed]);

  if (load.status === 'loading') {
    return <p>A carregar o mapa…</p>;
  }
  if (load.status === 'error') {
    return <p role="alert">Não foi possível carregar o mapa: {load.message}</p>;
  }

  async function act(alert: ScooterAlert, action: AlertAction | 'ticket') {
    // Giving a stolen scooter up retires it for good, so a click by mistake must not do it.
    if (
      action === 'loss' &&
      !window.confirm(
        `Dar a ${alert.scooterCode} como perdida? Sai da frota e não volta a ser usada.`,
      )
    ) {
      return;
    }
    setFeedback(null);
    setActing(`alert-${alert.id}`);
    try {
      let message = DONE[action](alert.scooterCode);
      if (action === 'ticket') {
        await openAlertTicket(alert.id);
      } else {
        const closed = await closeAlert(alert.id, action);
        if (action === 'recovery' && closed.scooterStatus === 'MAINTENANCE') {
          message = `${alert.scooterCode} recuperada: ${IN_MAINTENANCE}`;
        }
      }
      // The alert is closed; the scooter's new state comes with the next refresh.
      if (followed?.id === alert.id) follow(null);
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
      setFeedback({ kind: 'done', message });
    } catch (error) {
      setFeedback({
        kind: 'error',
        message: `Não foi possível tratar o alerta: ${(error as Error).message}`,
      });
    } finally {
      setActing(null);
    }
  }

  async function actOnUse(use: OverdueUse, action: 'loss' | 'loss-waiver' | 'lost-scooter-return') {
    if (
      action === 'loss' &&
      !window.confirm(
        `Dar a ${use.scooterCode} como perdida? ${use.residentName} paga a coima por atraso e a coima por perda.`,
      )
    ) {
      return;
    }
    setFeedback(null);
    setActing(`use-${use.useId}`);
    try {
      if (action === 'loss') {
        const lost = await declareUseLost(use.useId);
        replaceOverdue((list) => list.map((u) => (u.useId === use.useId ? lost : u)));
        setFeedback({
          kind: 'done',
          message: `${use.scooterCode} dada como perdida: coimas cobradas a ${use.residentName}`,
        });
      } else if (action === 'loss-waiver') {
        const waived = await waiveLossFine(use.useId);
        const back = waived.scooterStatus !== 'RETIRED';
        // SCRUM-1019: with the hub full, the fine is waived all the same and the scooter waits.
        replaceOverdue((list) =>
          back
            ? list.filter((u) => u.useId !== use.useId)
            : list.map((u) => (u.useId === use.useId ? waived : u)),
        );
        setFeedback({
          kind: 'done',
          message: `Coima por perda da ${use.scooterCode} perdoada a ${use.residentName}: ${
            back
              ? `a trotinete ${stateOf(waived)}`
              : 'o hub está cheio, a trotinete espera por um lugar'
          }`,
        });
      } else {
        const returned = await returnLostScooter(use.useId);
        replaceOverdue((list) => list.filter((u) => u.useId !== use.useId));
        setFeedback({
          kind: 'done',
          message: `${use.scooterCode} voltou ao ${use.hubName}: ${stateOf(returned)}`,
        });
      }
    } catch (error) {
      setFeedback({
        kind: 'error',
        message: `Não foi possível tratar a utilização: ${(error as Error).message}`,
      });
    } finally {
      setActing(null);
    }
  }

  function replaceOverdue(change: (list: OverdueUse[]) => OverdueUse[]) {
    setLoad((current) =>
      current.status === 'loaded'
        ? { ...current, live: { ...current.live, overdue: change(current.live.overdue) } }
        : current,
    );
  }

  const { hubs } = load;
  const { positions, alerts, overdue } = load.live;
  // Only when the map is created: later refreshes do not move what the user is looking at.
  const view = viewOf(hubs, positions);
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
      <MapContainer
        {...view}
        boundsOptions={{ padding: [30, 30], maxZoom: CLOSE_ZOOM }}
        style={{ height: '450px' }}
      >
        <TileLayer
          attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
          url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
          // The page sends no Referer (index.html, so activation tokens never leak); OpenStreetMap's
          // tile usage policy blocks requests without one, so the tiles send the origin only.
          referrerPolicy="strict-origin-when-cross-origin"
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
        {route && route.length > 0 && (
          <Polyline
            positions={route.map((point) => [point.latitude, point.longitude] as [number, number])}
            pathOptions={{ color: 'red' }}
          />
        )}
      </MapContainer>
      {followed && (
        <p>
          {route
            ? `Percurso da ${followed.scooterCode} desde o alerta: ${route.length} leituras.`
            : `A carregar o percurso da ${followed.scooterCode}…`}{' '}
          <button type="button" onClick={() => follow(null)}>
            Esconder percurso
          </button>
        </p>
      )}
      {routeError && <p role="alert">Não foi possível carregar o percurso: {routeError}</p>}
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
                        </button>{' '}
                        <button type="button" onClick={() => follow(alert)}>
                          Ver percurso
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
            ? 'Possível roubo: «Recuperada» volta a pôr a trotinete disponível (use-a com a trotinete já no hub: longe dele, a leitura seguinte abre outro alerta), «Perdida» tira-a da frota de vez; se voltar ao hub, o alerta fecha sozinho. Se tiver um ticket aberto, fica em manutenção. Excesso de velocidade: descarte o alerta ou abra um ticket de manutenção.'
            : 'O franqueado trata os alertas; aqui só se consultam.'}
        </small>
      </p>

      <h3>Trotinetes não devolvidas</h3>
      {overdue.length === 0 ? (
        <p>Não há trotinetes por devolver há mais de 48 horas.</p>
      ) : (
        <table aria-label="Trotinetes não devolvidas">
          <thead>
            <tr>
              <th scope="col">Trotinete</th>
              <th scope="col">Residente</th>
              <th scope="col">Hub</th>
              <th scope="col">Devia voltar</th>
              <th scope="col">Atraso</th>
              <th scope="col">Situação</th>
              {canAct && <th scope="col">Ações</th>}
            </tr>
          </thead>
          <tbody>
            {overdue.map((use) => (
              <tr key={use.useId}>
                <th scope="row">{use.scooterCode}</th>
                <td>{use.residentName}</td>
                <td>{use.hubName}</td>
                <td>{formatDate(use.expectedEndAt)}</td>
                <td>{formatDelay(use.lateMinutes)}</td>
                <td>{situationOf(use)}</td>
                {canAct && (
                  <td>
                    {use.lostAt === null ? (
                      <button
                        type="button"
                        disabled={acting !== null}
                        onClick={() => actOnUse(use, 'loss')}
                      >
                        Dar como perdida
                      </button>
                    ) : use.lossFineWaived ? (
                      <button
                        type="button"
                        disabled={acting !== null}
                        onClick={() => actOnUse(use, 'lost-scooter-return')}
                      >
                        Pôr de volta no hub
                      </button>
                    ) : (
                      <button
                        type="button"
                        disabled={acting !== null}
                        onClick={() => actOnUse(use, 'loss-waiver')}
                      >
                        Perdoar coima
                      </button>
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
            ? '«Dar como perdida» termina a utilização e cobra ao residente a coima por atraso e a coima por perda. Se a trotinete voltar inteira dentro de 14 dias, «Perdoar coima» devolve a coima por perda (ou anula-a, se o residente não a conseguiu pagar) e volta a pô-la disponível; se o hub estiver cheio, a coima é perdoada na mesma e a trotinete espera por um lugar: «Pôr de volta no hub» quando houver. Se tiver um ticket aberto, fica em manutenção.'
            : 'O franqueado decide se a trotinete fica perdida e se perdoa a coima; aqui só se consulta.'}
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
