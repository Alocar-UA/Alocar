import { randomUUID } from 'node:crypto';
import { expect } from '@playwright/test';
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
    /** `hubId` when the scooter is parked at a hub: stopped there, it is locked (US04). */
    async reading(code: string, at: Place, speedKmh: number, hubId: string | null = null) {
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
          hubId,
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
    /** The scooter detected a fault: the backend opens a maintenance ticket (BR11). */
    async fault(code: string, faultCode: string) {
      const message = {
        schemaVersion: '1.0.0',
        messageId: randomUUID(),
        type: 'event',
        timestamp: new Date().toISOString(),
        fleetId: 'alocar',
        vehicleId: code,
        data: {
          eventType: 'FAULT_RAISED',
          severity: 'WARNING',
          faultCode,
          lockState: null,
          description: 'E2E',
        },
      };
      await client.publishAsync(`fleet/alocar/vehicles/${code}/events`, JSON.stringify(message), {
        qos: 1,
      });
    },
    close: () => client.endAsync(),
  };
}

/** A place that many metres north of another. */
export function north(of: Place, meters: number): Place {
  return { lat: of.lat + meters / 111_195, lon: of.lon };
}

/**
 * Waits until the backend reads the broker: the simulator publishes the seeded TR-001 every 5 s, so
 * its last reading on the map is recent once the backend is subscribed (it retries every 30 s).
 */
export async function untilTheBackendReadsTelemetry(
  positions: () => Promise<{ scooterCode: string; recordedAt: string | null }[]>,
) {
  await expect
    .poll(
      async () => {
        const tr001 = (await positions()).find((p) => p.scooterCode === 'TR-001');
        return tr001?.recordedAt ? Date.now() - Date.parse(tr001.recordedAt) : Infinity;
      },
      { message: 'the backend reads the simulator telemetry', timeout: 60_000, intervals: [1_000] },
    )
    .toBeLessThan(15_000);
}
