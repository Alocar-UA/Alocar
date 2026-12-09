import { expect, test } from '@playwright/test';
import { AppShell } from '../pages/AppShell';
import { CurrentUsePage } from '../pages/CurrentUsePage';
import { LoginPage } from '../pages/LoginPage';
import { PickUpPage } from '../pages/PickUpPage';
import { newResidentWithScooter } from '../support/resident';
import { story } from '../support/story';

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
