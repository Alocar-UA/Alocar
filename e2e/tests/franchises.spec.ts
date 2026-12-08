import { expect, test } from '@playwright/test';
import { FleetPage } from '../pages/FleetPage';
import { FranchisesPage } from '../pages/FranchisesPage';
import { LoginPage } from '../pages/LoginPage';
import { DEMO } from '../support/accounts';
import { activateAndSignIn } from '../support/activation';
import { demoPassword } from '../support/env';
import { links } from '../support/story';
import { unique } from '../support/unique';

test(
  'the franchisor registers a franchise and its holder activates the account',
  links({ stories: ['SCRUM-104'], tasks: ['SCRUM-361'] }),
  async ({ page, browser }) => {
    const id = unique();
    const city = `Cidade E2E ${id}`;
    const holderEmail = `titular.${id}@exemplo.pt`;

    const login = new LoginPage(page);
    await login.goto();
    await login.signIn(DEMO.franchisor.email, demoPassword());
    await expect(page).toHaveURL(/\/franqueador\/franquias$/);

    const franchises = new FranchisesPage(page);
    await franchises.register(city, holderEmail);
    await expect(franchises.list).toContainText(city);
    await expect(franchises.status).toContainText(`Envie este link a ${holderEmail}`);
    const link = await franchises.activationLink.inputValue();

    await activateAndSignIn(browser, link, holderEmail, async (holderPage) => {
      await expect(holderPage).toHaveURL(/\/franqueado\/frota$/);
      await expect(holderPage.getByText(`${holderEmail} · ${city}`)).toBeVisible();
      await expect(holderPage.getByText('Esta subfrota ainda não tem hubs.')).toBeVisible();
      await expect(new FleetPage(holderPage).activationLink).toHaveCount(0);
    });
  },
);
