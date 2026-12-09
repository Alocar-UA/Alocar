import 'leaflet/dist/leaflet.css';
import { useEffect, useState } from 'react';
import { Circle, CircleMarker, MapContainer, Popup, TileLayer } from 'react-leaflet';
import {
  fetchFranchiseHubs,
  fetchFranchisePositions,
  fetchHubs,
  fetchSubfleetPositions,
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
  | { status: 'loaded'; hubs: HubOnMap[]; positions: ScooterPosition[] };

const formatTime = (iso: string) => new Date(iso).toLocaleTimeString('pt-PT');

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

/**
 * US12 (UC10, BR9): the live map of the franchise for the franchisee, or of one residence for its
 * manager (BR12). It asks for the last positions every 5 s; each hub on the map shows its 50 m area.
 */
export function MapPage({ franchiseId, subfleetId }: Scope) {
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const [refreshError, setRefreshError] = useState<string | null>(null);

  useEffect(() => {
    // A late answer for an earlier scope, or after the page closed, must not be shown.
    let ignore = false;
    const scope: Scope = franchiseId !== undefined ? { franchiseId } : { subfleetId: subfleetId! };
    const positions = () =>
      scope.franchiseId !== undefined
        ? fetchFranchisePositions(scope.franchiseId)
        : fetchSubfleetPositions(scope.subfleetId);

    Promise.all([hubsOnMap(scope), positions()])
      .then(([hubs, loaded]) => {
        if (!ignore) setLoad({ status: 'loaded', hubs, positions: loaded });
      })
      .catch((error: Error) => {
        if (!ignore) setLoad({ status: 'error', message: error.message });
      });

    const timer = setInterval(() => {
      positions()
        .then((loaded) => {
          if (ignore) return;
          setLoad((current) =>
            current.status === 'loaded' ? { ...current, positions: loaded } : current,
          );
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

  const { hubs, positions } = load;
  const centre = centreOf(hubs, positions);
  return (
    <>
      {refreshError && (
        <p role="alert">
          Não foi possível atualizar o mapa: {refreshError}. Mostram-se as últimas posições
          conhecidas.
        </p>
      )}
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
