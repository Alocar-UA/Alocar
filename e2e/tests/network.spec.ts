import { expect, test } from '@playwright/test';
import { AppShell } from '../pages/AppShell';
import { FranchisesPage } from '../pages/FranchisesPage';
import { LoginPage } from '../pages/LoginPage';
import { NetworkPage } from '../pages/NetworkPage';
import { DEMO } from '../support/accounts';
import { demoPassword } from '../support/env';
import { story } from '../support/story';
import { unique } from '../support/unique';

/**
 * US17: the franchisor sees every franchise of the network side by side. A franchise registered for
 * this test has a row of zeros; the demo franchises are there too (other tests add uses to them, so
 * only their rows are checked).
 */
test(
  'the franchisor compares the franchises of the network side by side',
  story('SCRUM-105'),
  async ({ page }) => {
    const id = unique();
    const city = `Cidade Rede ${id}`;
    const login = new LoginPage(page);
    await login.goto();
    await login.signIn(DEMO.franchisor.email, demoPassword());
    const franchises = new FranchisesPage(page);
    await franchises.register(city, `titular.rede.${id}@exemplo.pt`);
    await expect(franchises.list).toContainText(city);

    const network = new NetworkPage(page);
    await network.open();

    await expect(new AppShell(page).heading('Indicadores da rede')).toBeVisible();
    await expect(network.table).toBeVisible();
    await expect(network.cellsOf(city)).toHaveText([
      '0',
      '0',
      '0',
      '—',
      '0',
      /^0,00\s€$/,
      /^0,00\s€$/,
      /^0,00\s€$/,
      '0',
    ]);
    await expect(network.cellsOf('Vale da Ria')).toHaveCount(9);
    await expect(network.cellsOf('Porto Sereno')).toHaveCount(9);
  },
);
