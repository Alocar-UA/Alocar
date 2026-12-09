import { expect, test } from '@playwright/test';
import { AppShell } from '../pages/AppShell';
import { LoginPage } from '../pages/LoginPage';
import { PickUpPage } from '../pages/PickUpPage';
import { newResidentWithScooter } from '../support/resident';
import { story } from '../support/story';

test(
  'a resident picks up a free scooter, sees the price first and pays it',
  story('SCRUM-91'),
  async ({ page, request }) => {
    const resident = await newResidentWithScooter(request);
    const login = new LoginPage(page);
    await login.goto();
    await login.signIn(resident.email, resident.password);
    const shell = new AppShell(page);
    await expect(shell.heading('Hubs')).toBeVisible();

    await shell.menu.getByRole('link', { name: 'Levantar' }).click();
    await expect(shell.heading('Levantar trotinete')).toBeVisible();
    const pickUp = new PickUpPage(page);
    await pickUp.chooseHub(resident.hubName);
    await expect(page.getByText('Horário: aberto 24 horas')).toBeVisible();
    await pickUp.chooseScooter(resident.scooterCode);
    await pickUp.setDuration(30);

    // Network tariff of the demo franchise: 5 cents a minute, 20 cents a late minute from 10 min.
    await expect(pickUp.total).toHaveText('Total a pagar: 1,50 €');
    await expect(pickUp.fine).toHaveText('Coima de 0,20 € por minuto a partir de 10 min de atraso');
    await pickUp.pay();

    // The end time depends on when the test runs; Intl puts a no-break space before the euro sign.
    await expect(pickUp.confirmation).toHaveText(
      new RegExp(
        `^Utilização iniciada: trotinete ${resident.scooterCode} até \\d{2}:\\d{2}\\. Pagou 1,50\\s€\\.$`,
      ),
    );

    await pickUp.goto();
    await pickUp.chooseHub(resident.hubName);
    await expect(pickUp.noScooters).toBeVisible();
  },
);
