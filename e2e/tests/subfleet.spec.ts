import { expect, test } from '@playwright/test';
import { FleetPage } from '../pages/FleetPage';
import { FranchisesPage } from '../pages/FranchisesPage';
import { JoinPage } from '../pages/JoinPage';
import { LoginPage } from '../pages/LoginPage';
import { DEMO } from '../support/accounts';
import { activateAndSignIn } from '../support/activation';
import { demoPassword } from '../support/env';
import { story } from '../support/story';
import { newPassword, unique } from '../support/unique';

/** On a franchise of its own, registered for this test: it starts without subfleets. */
test(
  'the holder of a new franchise creates its first subfleet and manages the join link',
  story('SCRUM-98'),
  async ({ page, browser }) => {
    const id = unique();
    const holderEmail = `titular.subfrota.${id}@exemplo.pt`;
    const subfleetName = `Residência E2E ${id}`;
    const login = new LoginPage(page);
    await login.goto();
    await login.signIn(DEMO.franchisor.email, demoPassword());
    const franchises = new FranchisesPage(page);
    await franchises.register(`Cidade Subfrota ${id}`, holderEmail);
    const activationLink = await franchises.activationLink.inputValue();

    await activateAndSignIn(browser, activationLink, holderEmail, async (holderPage) => {
      const fleet = new FleetPage(holderPage);
      await expect(fleet.noSubfleets).toBeVisible();

      await fleet.createSubfleet(subfleetName);
      await expect(fleet.status).toHaveText(`Subfrota criada: ${subfleetName}`);
      const firstLink = await fleet.joinLink.inputValue();

      // The new residence is ready for hubs, which a franchise without subfleets could not have.
      await fleet.registerHub(`Hub E2E ${id}`, 'E2E', 4);
      await expect(fleet.status).toHaveText(`Hub registado: Hub E2E ${id}`);

      await fleet.generateJoinLink();
      await expect(fleet.status).toContainText('O anterior deixou de funcionar.');
      const secondLink = await fleet.joinLink.inputValue();
      expect(secondLink).not.toBe(firstLink);

      // A resident (signed out) is refused with the replaced link and joins with the new one.
      const context = await browser.newContext();
      try {
        const residentPage = await context.newPage();
        const join = new JoinPage(residentPage);
        const email = `residente.subfrota.${id}@exemplo.pt`;
        const password = newPassword();
        await residentPage.goto(firstLink);
        await join.signUp(`Residente E2E ${id}`, email, password);
        await expect(join.error).toHaveText('Link de adesão inválido');

        await residentPage.goto(secondLink);
        await join.signUp(`Residente E2E ${id}`, email, password);
        await expect(join.created(subfleetName)).toBeVisible();

        await fleet.disableJoinLink();
        await expect(fleet.status).toContainText('desativado. Quem já aderiu mantém a conta.');
        await expect(fleet.joinLink).toHaveCount(0);
        await residentPage.goto(secondLink);
        await join.signUp(`Vizinho E2E ${id}`, `vizinho.${id}@exemplo.pt`, password);
        await expect(join.error).toBeVisible();
      } finally {
        await context.close();
      }
    });
  },
);
