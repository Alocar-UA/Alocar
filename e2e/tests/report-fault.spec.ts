import { expect, test } from '@playwright/test';
import { AppShell } from '../pages/AppShell';
import { LoginPage } from '../pages/LoginPage';
import { PickUpPage } from '../pages/PickUpPage';
import { ReportFaultPage } from '../pages/ReportFaultPage';
import { newResidentWithScooter } from '../support/resident';
import { story } from '../support/story';

test(
  'a resident reports a fault and the scooter can no longer be picked up',
  story('SCRUM-95'),
  async ({ page, request }) => {
    const resident = await newResidentWithScooter(request);
    const login = new LoginPage(page);
    await login.goto();
    await login.signIn(resident.email, resident.password);
    const shell = new AppShell(page);
    await expect(shell.heading('Hubs')).toBeVisible();

    await shell.menu.getByRole('link', { name: 'Reportar avaria' }).click();
    await expect(shell.heading('Reportar avaria')).toBeVisible();
    const fault = new ReportFaultPage(page);
    await fault.chooseHub(resident.hubName);
    await fault.report(resident.scooterCode, 'O travão não prende');

    await expect(fault.confirmation).toHaveText(
      `Avaria reportada. A trotinete ${resident.scooterCode} está em manutenção e não pode ser levantada até ser reparada.`,
    );
    await expect(fault.noScooters).toBeVisible();

    // BR11: the only scooter of the hub is in maintenance, so there is none to pick up.
    const pickUp = new PickUpPage(page);
    await pickUp.goto();
    await pickUp.chooseHub(resident.hubName);
    await expect(pickUp.noScooters).toBeVisible();
  },
);
