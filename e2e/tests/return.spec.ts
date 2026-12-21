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
import { north, telemetry, untilTheBackendReadsTelemetry, type Place } from '../support/telemetry';

test(
  'a resident returns the scooter at the pick-up hub on time and pays no fine',
  story('SCRUM-92'),
  async ({ page, request }) => {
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

    // Returned right after picking up: no delay, so no fine (BR8). The fine path needs the
    // server clock to move, so it is covered by the Vitest and backend tests.
    await currentUse.returnAt(resident.hubName);
    await expect(currentUse.confirmation).toHaveText('Trotinete devolvida. Sem coima.');
    await expect(currentUse.noActiveUse).toBeVisible();

    await currentUse.goto();
    await expect(currentUse.noActiveUse).toBeVisible();
    await expect(currentUse.returnButton(resident.hubName)).toBeHidden();

    await shell.menu.getByRole('link', { name: 'Levantar' }).click();
    await pickUp.chooseHub(resident.hubName);
    await expect(pickUp.scooter(resident.scooterCode)).toBeVisible();
  },
);

test(
  'locking the scooter back at its hub ends the use without the app',
  story('SCRUM-92'),
  async ({ page, request }) => {
    const hub: Place = { lat: 40.648, lon: -8.64 };
    const resident = await newResidentWithScooter(request, hub);
    const franchisee = await apiAs(request, DEMO.franchisee.email, demoPassword());
    const franchiseId = await myFranchiseId(franchisee);
    await untilTheBackendReadsTelemetry(
      async () =>
        (await franchisee.get(`/api/v1/franchises/${franchiseId}/scooter-positions`)) as {
          scooterCode: string;
          recordedAt: string | null;
        }[],
    );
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
      const currentUse = new CurrentUsePage(page);
      await readings.reading(resident.scooterCode, north(hub, 300), 15);
      // The reading takes a moment through the broker; the screen shows it when the page is opened.
      await expect(async () => {
        await currentUse.goto();
        await expect(currentUse.lockToFinish).toBeVisible({ timeout: 1_000 });
      }).toPass({ timeout: 15_000 });
      await expect(currentUse.returnButton(resident.hubName)).toBeHidden();

      await readings.reading(resident.scooterCode, hub, 0, 'hub-e2e');

      // The screen asks again every 5 s while the scooter is away.
      await expect(currentUse.confirmation).toHaveText('Trotinete devolvida. Sem coima.', {
        timeout: 10_000,
      });
      await expect(currentUse.noActiveUse).toBeVisible();
    } finally {
      await readings.close();
    }
  },
);
