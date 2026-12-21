import type { APIRequestContext } from '@playwright/test';
import { DEMO } from './accounts';
import {
  addScooter,
  apiAs,
  createSubfleet,
  generateJoinLink,
  myFranchiseId,
  registerHub,
  signUpResident,
} from './api';
import { demoPassword } from './env';
import type { Place } from './telemetry';
import { newPassword, unique } from './unique';

export interface NewResident {
  email: string;
  password: string;
  subfleetName: string;
  hubName: string;
  scooterCode: string;
}

/**
 * A resident of their own new residence, with one hub without hours (so always open) and one free
 * scooter there. Made through the API with the demonstration franchisee; the demonstration data is
 * left as it is, and the test does not depend on the time it runs. With `hubAt` the hub is on the map,
 * so the scooter's lock can end the use (US04).
 */
export async function newResidentWithScooter(
  request: APIRequestContext,
  hubAt?: Place,
): Promise<NewResident> {
  const id = unique();
  const subfleetName = `Residência E2E ${id}`;
  const hubName = `Hub E2E ${id}`;
  const email = `residente.${id}@exemplo.pt`;
  const password = newPassword();

  const franchisee = await apiAs(request, DEMO.franchisee.email, demoPassword());
  const subfleet = await createSubfleet(franchisee, await myFranchiseId(franchisee), subfleetName);
  const hub = await registerHub(franchisee, subfleet.id, {
    name: hubName,
    block: 'E2E',
    capacity: 4,
    ...(hubAt && { latitude: hubAt.lat, longitude: hubAt.lon }),
  });
  const scooter = await addScooter(franchisee, hub.id);
  const token = await generateJoinLink(franchisee, subfleet.id);
  await signUpResident(request, token, `Residente E2E ${id}`, email, password);

  return { email, password, subfleetName, hubName, scooterCode: scooter.code };
}
