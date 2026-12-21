import { expect, test } from '@playwright/test';
import { ActivatePage } from '../pages/ActivatePage';
import { FleetPage } from '../pages/FleetPage';
import { FranchisesPage } from '../pages/FranchisesPage';
import { LoginPage } from '../pages/LoginPage';
import { DEMO } from '../support/accounts';
import { activateAndSignIn } from '../support/activation';
import { demoPassword } from '../support/env';
import { links } from '../support/story';
import { newPassword, unique } from '../support/unique';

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

/** On a franchise registered for this test: the holder's first link went to the wrong email. */
test(
  'the franchisor invites the holder again and only the new link works',
  links({ stories: ['SCRUM-104'], tasks: ['SCRUM-1157'] }),
  async ({ page, browser }) => {
    const id = unique();
    const city = `Cidade Reconvite ${id}`;
    const holderEmail = `titular.certo.${id}@exemplo.pt`;
    const login = new LoginPage(page);
    await login.goto();
    await login.signIn(DEMO.franchisor.email, demoPassword());

    const franchises = new FranchisesPage(page);
    await franchises.register(city, `titular.engano.${id}@exemplo.pt`);
    const firstLink = await franchises.activationLink.inputValue();

    await franchises.inviteHolder(city, holderEmail);
    await expect(franchises.status).toContainText(`Envie este link a ${holderEmail}`);
    const newLink = await franchises.activationLink.inputValue();
    expect(newLink).not.toBe(firstLink);

    const context = await browser.newContext();
    try {
      const wrongPerson = await context.newPage();
      await wrongPerson.goto(firstLink);
      const activate = new ActivatePage(wrongPerson);
      await activate.activate(newPassword());
      await expect(activate.error).toBeVisible();
    } finally {
      await context.close();
    }

    await activateAndSignIn(browser, newLink, holderEmail, async (holderPage) => {
      await expect(holderPage).toHaveURL(/\/franqueado\/frota$/);
      await expect(holderPage.getByText(`${holderEmail} · ${city}`)).toBeVisible();
    });

    // The holder is active now, so there is nobody left to invite.
    await franchises.inviteHolder(city, holderEmail);
    await expect(franchises.error).toHaveText('A conta já foi ativada');
  },
);
