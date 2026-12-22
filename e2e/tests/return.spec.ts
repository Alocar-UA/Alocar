import { expect, test } from '@playwright/test';
import { AppShell } from '../pages/AppShell';
import { CurrentUsePage } from '../pages/CurrentUsePage';
import { LoginPage } from '../pages/LoginPage';
import { PickUpPage } from '../pages/PickUpPage';
import { newResidentWithScooter } from '../support/resident';
import { DEMO } from '../support/accounts';
import { apiAs, myFranchiseId } from '../support/api';
import { demoPassword } from '../support/env';
import { story } from '../support/story';
import { north, telemetry, type Place } from '../support/telemetry';

test(
  'a resident returns the scooter at the pick-up hub on time and pays no fine',
  story('SCRUM-92'),
  async ({ page, request }) => {
    test.setTimeout(150_000);
    const resident = await newResidentWithScooter(request);
    const login = new LoginPage(page);
    await login.goto();
    await login.signIn(resident.email, resident.password);
    const shell = new AppShell(page);
    await expect(shell.heading('Hubs')).toBeVisible();

    const pickUp = new PickUpPage(page);
    await pickUp.goto();
    await pickUp.chooseHub(resident.hubName);
    await pickUp.chooseScooter(resident.scooterCode);
    await pickUp.setDuration(30);
    await pickUp.pay();
    await expect(pickUp.confirmation).toBeVisible();

    await pickUp.currentUseLink.click();
    await expect(shell.heading('Utilização em curso')).toBeVisible();
    const currentUse = new CurrentUsePage(page);
    // Start and end depend on when the test runs; Intl puts a no-break space before the euro sign.
    await expect(currentUse.details).toHaveText([
      resident.scooterCode,
      resident.hubName,
      /^\d{2}:\d{2}$/,
      /^\d{2}:\d{2}$/,
      /^1,50\s€$/,
    ]);

    await expect(currentUse.lockToFinish).toBeVisible();
    await expect(page.getByRole('button', { name: /devolver/i })).toHaveCount(0);

    // The simulator plays the resident: it rides the scooter for a minute and locks it back at its
    // hub. Well before the 30 minutes, so no fine (BR8). The fine path needs the server clock to
    // move, so it is covered by the Vitest and backend tests.
    await expect(currentUse.confirmation).toHaveText('Trotinete devolvida. Sem coima.', {
      timeout: 100_000,
    });
    await expect(currentUse.noActiveUse).toBeVisible();

    await currentUse.goto();
    await expect(currentUse.noActiveUse).toBeVisible();

    await shell.menu.getByRole('link', { name: 'Levantar' }).click();
    await pickUp.chooseHub(resident.hubName);
    await expect(pickUp.scooter(resident.scooterCode)).toBeVisible();
  },
);

test(
  'locking the scooter at another hub does not end the use; locking it at its own does',
  story('SCRUM-92'),
  async ({ page, request }) => {
    const hub: Place = { lat: 40.648, lon: -8.64 };
    const resident = await newResidentWithScooter(request, hub);
    const franchisee = await apiAs(request, DEMO.franchisee.email, demoPassword());
    const franchiseId = await myFranchiseId(franchisee);
    async function latitude() {
      const positions = (await franchisee.get(
        `/api/v1/franchises/${franchiseId}/scooter-positions`,
      )) as { scooterCode: string; latitude: number | null }[];
      return positions.find((p) => p.scooterCode === resident.scooterCode)?.latitude ?? 0;
    }
    // The scooter said at which hub it is locked, so the use knows where it has to come back to.
    await expect.poll(latitude, { timeout: 15_000 }).toBeCloseTo(hub.lat, 5);

    const login = new LoginPage(page);
    await login.goto();
    await login.signIn(resident.email, resident.password);
    await expect(new AppShell(page).heading('Hubs')).toBeVisible();
    const pickUp = new PickUpPage(page);
    await pickUp.goto();
    await pickUp.chooseHub(resident.hubName);
    await pickUp.chooseScooter(resident.scooterCode);
    await pickUp.setDuration(30);
    await pickUp.pay();
    await expect(pickUp.confirmation).toBeVisible();

    const readings = await telemetry();
    try {
      const itsHub = await readings.takeOver(resident.scooterCode, { inUse: true });
      const currentUse = new CurrentUsePage(page);
      await currentUse.goto();
      await expect(currentUse.lockToFinish).toBeVisible();

      const elsewhere = north(hub, 400);
      await readings.reading(resident.scooterCode, north(hub, 300), 15);
      await readings.reading(resident.scooterCode, elsewhere, 0, 'hub-e2e-other');
      // Seen by the backend, and the use goes on.
      await expect.poll(latitude).toBeCloseTo(elsewhere.lat, 5);
      await currentUse.goto();
      await expect(currentUse.lockToFinish).toBeVisible();

      await readings.reading(resident.scooterCode, hub, 0, itsHub);
      // The screen asks again every 5 s.
      await expect(currentUse.confirmation).toHaveText('Trotinete devolvida. Sem coima.', {
        timeout: 10_000,
      });
      await expect(currentUse.noActiveUse).toBeVisible();
    } finally {
      await readings.close();
    }
  },
);
