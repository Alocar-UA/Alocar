import type { ReactNode } from 'react';

/**
 * Stands in for react-leaflet in Vitest (jsdom has no layout for Leaflet): each layer is a plain
 * element carrying what the page gave it, so tests read markers, hub areas and routes from the DOM.
 * Use with `vi.mock('react-leaflet', () => import('./testing/reactLeafletMock'))`.
 */
type LatLng = [number, number];

export function MapContainer({ children }: { children?: ReactNode }) {
  return <div data-testid="map">{children}</div>;
}

export function TileLayer() {
  return null;
}

export function CircleMarker({
  center,
  pathOptions,
  children,
}: {
  center: LatLng;
  pathOptions?: { color?: string };
  children?: ReactNode;
}) {
  return (
    <div
      data-testid="scooter-marker"
      data-center={center.join(',')}
      data-color={pathOptions?.color}
    >
      {children}
    </div>
  );
}

export function Circle({ center, radius }: { center: LatLng; radius: number }) {
  return <div data-testid="hub-area" data-center={center.join(',')} data-radius={radius} />;
}

export function Polyline({ positions }: { positions: LatLng[] }) {
  return <div data-testid="route" data-positions={JSON.stringify(positions)} />;
}

export function Popup({ children }: { children?: ReactNode }) {
  return <div>{children}</div>;
}

export function Tooltip({ children }: { children?: ReactNode }) {
  return <div>{children}</div>;
}
