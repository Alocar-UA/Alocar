import { randomUUID } from 'node:crypto';
import { expect } from '@playwright/test';
import mqtt from 'mqtt';

/** Where a scooter is, in degrees. */
export interface Place {
  lat: number;
  lon: number;
}

/** What the backend announces of a scooter to the fleet simulator. */
interface Assignment {
  data: { hubId: string; position: Place | null; inUse: boolean };
}

/**
 * Publishes readings on the stack's MQTT broker, as the fleet simulator does (contract 1.0.0), for
 * scooters the test created. The simulator reports every scooter of the app, these too, so a test
 * takes its scooter over first; otherwise the two would contradict each other.
 */
export async function telemetry() {
  const client = await mqtt.connectAsync(process.env.E2E_MQTT_URL ?? 'mqtt://localhost:1883');
  let lastReadingAt = 0;

  return {
    /**
     * Takes the scooter from the simulator: waits until the backend announced it, picked up or not,
     * and deletes the announcement. The backend announces it again when a use starts or ends.
     * Returns the id the fleet gives to its hub.
     */
    async takeOver(code: string, { inUse }: { inUse: boolean }): Promise<string> {
      const topic = `fleet/alocar/vehicles/${code}/assignment`;
      let hubId: string | null = null;
      let deleted = false;
      const listener = (from: string, payload: Buffer) => {
        if (from !== topic) {
          return;
        }
        if (payload.length === 0) {
          deleted = true;
          return;
        }
        const { data } = JSON.parse(payload.toString()) as Assignment;
        hubId = data.inUse === inUse ? data.hubId : null;
      };
      client.on('message', listener);
      await client.subscribeAsync(topic, { qos: 1 });
      await expect
        .poll(() => hubId, { message: `the backend announces ${code}`, timeout: 15_000 })
        .not.toBeNull();
      // Back from the broker, so the simulator got it too.
      await client.publishAsync(topic, '', { qos: 1, retain: true });
      await expect.poll(() => deleted, { message: `${code} is taken over` }).toBe(true);
      await client.unsubscribeAsync(topic);
      client.off('message', listener);
      return hubId!;
    },
    /** `hubId` when the scooter is at a hub: stopped there, it is locked, and moving unlocked (US04). */
    async reading(code: string, at: Place | null, speedKmh: number, hubId: string | null = null) {
      // The backend ignores a reading that is not newer than the last one.
      lastReadingAt = Math.max(Date.now(), lastReadingAt + 1);
      const message = {
        schemaVersion: '1.0.0',
        messageId: randomUUID(),
        type: 'telemetry',
        timestamp: new Date(lastReadingAt).toISOString(),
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

/** The scooter in use leaves its hub and is locked there again, which ends the use (US04). */
export async function rideAndLockAtItsHub(scooterCode: string) {
  const readings = await telemetry();
  try {
    const hubId = await readings.takeOver(scooterCode, { inUse: true });
    // Without a position the contract asks for the hub: this one is unlocked there.
    await readings.reading(scooterCode, null, 15, hubId);
    await readings.reading(scooterCode, null, 0, hubId);
  } finally {
    await readings.close();
  }
}

/** A place that many metres north of another. */
export function north(of: Place, meters: number): Place {
  return { lat: of.lat + meters / 111_195, lon: of.lon };
}

/**
 * Waits until the backend reads the broker: the simulator reports the seeded TR-001 every 5 s, so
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
