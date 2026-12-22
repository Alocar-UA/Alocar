import { expect, test } from '@playwright/test';
import { AppShell } from '../pages/AppShell';
import { CurrentUsePage } from '../pages/CurrentUsePage';
import { HistoryPage } from '../pages/HistoryPage';
import { LoginPage } from '../pages/LoginPage';
import { PickUpPage } from '../pages/PickUpPage';
import { newResidentWithScooter } from '../support/resident';
import { story } from '../support/story';
import { rideAndLockAtItsHub } from '../support/telemetry';

const DATE_TIME = /^\d{2}\/\d{2}\/\d{4} \d{2}:\d{2}$/;

test(
  'a resident sees the use and its payment in the history after returning the scooter',
  story('SCRUM-94'),
  async ({ page, request }) => {
    const resident = await newResidentWithScooter(request);
    const login = new LoginPage(page);
    await login.goto();
    await login.signIn(resident.email, resident.password);
    const shell = new AppShell(page);
    await expect(shell.heading('Hubs')).toBeVisible();

    await shell.menu.getByRole('link', { name: 'Histórico' }).click();
    await expect(shell.heading('Histórico')).toBeVisible();
    const history = new HistoryPage(page);
    await expect(history.noUses).toBeVisible();
    await expect(history.noPayments).toBeVisible();

    const pickUp = new PickUpPage(page);
    await pickUp.goto();
    await pickUp.chooseHub(resident.hubName);
    await pickUp.chooseScooter(resident.scooterCode);
    await pickUp.setDuration(30);
    await pickUp.pay();
    await expect(pickUp.confirmation).toBeVisible();
    const currentUse = new CurrentUsePage(page);
    await currentUse.goto();
    await expect(currentUse.lockToFinish).toBeVisible();
    await rideAndLockAtItsHub(resident.scooterCode);
    // The screen asks again every 5 s.
    await expect(currentUse.confirmation).toHaveText('Trotinete devolvida. Sem coima.', {
      timeout: 10_000,
    });

    await shell.menu.getByRole('link', { name: 'Histórico' }).click();
    await expect(shell.heading('Histórico')).toBeVisible();
    // Dates depend on when the test runs; Intl puts a no-break space before the euro sign.
    await expect(history.rows(history.uses)).toHaveCount(1);
    await expect(history.cells(history.uses, 0)).toHaveText([
      DATE_TIME,
      resident.scooterCode,
      '30 min',
      /^1,50\s€$/,
      'Devolvida',
    ]);
    await expect(history.rows(history.payments)).toHaveCount(1);
    await expect(history.cells(history.payments, 0)).toHaveText([
      DATE_TIME,
      'Utilização',
      resident.scooterCode,
      /^1,50\s€$/,
      'Pago',
    ]);
    await expect(history.noUses).toBeHidden();
    await expect(history.noPayments).toBeHidden();
  },
);
