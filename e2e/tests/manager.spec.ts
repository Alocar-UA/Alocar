import { expect, test } from '@playwright/test';
import { AppShell } from '../pages/AppShell';
import { FleetPage } from '../pages/FleetPage';
import { LoginPage } from '../pages/LoginPage';
import { DEMO } from '../support/accounts';
import { activateAndSignIn } from '../support/activation';
import { apiAs, createSubfleet, myFranchiseId } from '../support/api';
import { demoPassword } from '../support/env';
import { task } from '../support/story';
import { unique } from '../support/unique';

test(
  'the franchisee invites a manager who activates the account and signs in',
  task('SCRUM-361'),
  async ({ page, browser, request }) => {
    const id = unique();
    const subfleetName = `Residência E2E ${id}`;
    const managerEmail = `gestor.${id}@exemplo.pt`;

    const franchisee = await apiAs(request, DEMO.franchisee.email, demoPassword());
    await createSubfleet(franchisee, await myFranchiseId(franchisee), subfleetName);

    const login = new LoginPage(page);
    await login.goto();
    await login.signIn(DEMO.franchisee.email, demoPassword());
    await expect(page).toHaveURL(/\/franqueado\/frota$/);

    const fleet = new FleetPage(page);
    await fleet.inviteManager(subfleetName, managerEmail);
    await expect(fleet.invitationStatus).toContainText(`Envie este link a ${managerEmail}`);
    const link = await fleet.activationLink.inputValue();

    await activateAndSignIn(browser, link, managerEmail, async (managerPage) => {
      await expect(managerPage).toHaveURL(/\/$/);
      await expect(new AppShell(managerPage).menu.getByRole('link')).toHaveText([
        'Hubs',
        'Horário do hub',
        'Mapa',
        'Manutenção',
        'Link de adesão',
      ]);
      await expect(managerPage.getByText(`${managerEmail} · ${subfleetName}`)).toBeVisible();
    });
  },
);
