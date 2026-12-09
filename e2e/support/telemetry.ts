import { randomUUID } from 'node:crypto';
import mqtt from 'mqtt';

/** Where a scooter is, in degrees. */
export interface Place {
  lat: number;
  lon: number;
}

/**
 * Publishes readings on the stack's MQTT broker, as the fleet simulator does (contract 1.0.0), for
 * scooters the test created: the simulator only publishes the seeded ones, so it never moves these.
 */
export async function telemetry() {
  const client = await mqtt.connectAsync(process.env.E2E_MQTT_URL ?? 'mqtt://localhost:1883');
  return {
    async reading(code: string, at: Place, speedKmh: number) {
      const message = {
        schemaVersion: '1.0.0',
        messageId: randomUUID(),
        type: 'telemetry',
        timestamp: new Date().toISOString(),
        fleetId: 'alocar',
        vehicleId: code,
        data: {
          batteryPercent: 80,
          lockState: speedKmh > 0 ? 'unlocked' : 'locked',
          position: at,
          hubId: null,
          faultCode: null,
          speedKmh,
        },
      };
      await client.publishAsync(
        `fleet/alocar/vehicles/${code}/telemetry`,
        JSON.stringify(message),
        {
          qos: 1,
        },
      );
    },
    close: () => client.endAsync(),
  };
}

/** A place that many metres north of another. */
export function north(of: Place, meters: number): Place {
  return { lat: of.lat + meters / 111_195, lon: of.lon };
}
