import { expect, test } from '@playwright/test';
import { HubsPage } from '../pages/HubsPage';
import { LoginPage } from '../pages/LoginPage';
import { DEMO } from '../support/accounts';
import { demoPassword } from '../support/env';
import { story } from '../support/story';

test(
  'a resident sees the hubs with free scooters and opening hours',
  story('SCRUM-90'),
  async ({ page }) => {
    const login = new LoginPage(page);
    const hubs = new HubsPage(page);

    await login.goto();
    await login.signIn(DEMO.resident.email, demoPassword());

    await expect(page).toHaveURL('/');
    await expect(hubs.hub('Hub Bloco A')).toHaveText(/\d+ trotinetes? livres?, aberto /);
  },
);
