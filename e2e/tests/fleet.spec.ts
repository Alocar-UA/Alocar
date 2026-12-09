import { expect, test, type Page } from '@playwright/test';
import { FleetPage } from '../pages/FleetPage';
import { LoginPage } from '../pages/LoginPage';
import { DEMO } from '../support/accounts';
import { apiAs, myFranchiseId, registerHub, subfleetIdByName } from '../support/api';
import { demoPassword } from '../support/env';
import { story } from '../support/story';
import { unique } from '../support/unique';

const SUBFLEET = 'Residencial Quinta das Acácias';
const OTHER_SUBFLEET = 'Condomínio Jardim do Rio';

async function openFleet(page: Page) {
  const login = new LoginPage(page);
  await login.goto();
  await login.signIn(DEMO.franchisee.email, demoPassword());
  await expect(page).toHaveURL(/\/franqueado\/frota$/);
  const fleet = new FleetPage(page);
  await fleet.chooseSubfleet(SUBFLEET);
  return fleet;
}

async function registerNewHub(fleet: FleetPage, name: string) {
  await fleet.registerHub(name, 'E2E', 5);
  await expect(fleet.status).toHaveText(`Hub registado: ${name}`);
}

async function addScooterAndReadCode(fleet: FleetPage, hubName: string) {
  await fleet.addScooter(hubName);
  await expect(fleet.status).toHaveText(new RegExp(`^Trotinete \\S+ adicionada ao ${hubName}$`));
  const text = (await fleet.status.textContent()) ?? '';
  return text.split(' ')[1];
}

test(
  'the franchisee registers a hub and adds a scooter to it',
  story('SCRUM-99'),
  async ({ page }) => {
    const hubName = `Hub E2E ${unique()}`;
    const fleet = await openFleet(page);

    await registerNewHub(fleet, hubName);
    const section = fleet.hubSection(hubName);
    await expect(section.getByText('Sem trotinetes.')).toBeVisible();

    const code = await addScooterAndReadCode(fleet, hubName);

    await expect(fleet.status).toHaveText(`Trotinete ${code} adicionada ao ${hubName}`);
    await expect(section.getByRole('listitem')).toHaveText(`${code} (disponível)`);
  },
);

test(
  'the franchisee transfers a scooter to a hub of another subfleet and sees the history',
  story('SCRUM-99'),
  async ({ page, request }) => {
    const id = unique();
    const hub1 = `Hub E2E ${id}-a`;
    const hub2 = `Hub E2E ${id}-b`;
    // US11/BR1: the target hub is in another subfleet of the same franchise.
    const franchisee = await apiAs(request, DEMO.franchisee.email, demoPassword());
    const franchiseId = await myFranchiseId(franchisee);
    const otherSubfleetId = await subfleetIdByName(franchisee, franchiseId, OTHER_SUBFLEET);
    await registerHub(franchisee, otherSubfleetId, { name: hub2, block: 'E2E', capacity: 5 });

    const fleet = await openFleet(page);
    await registerNewHub(fleet, hub1);
    const code = await addScooterAndReadCode(fleet, hub1);

    await fleet.transfer(code, `${hub2} (${OTHER_SUBFLEET})`);

    await expect(fleet.status).toHaveText(`${code} transferida para ${hub2}`);
    await expect(fleet.transferHistory.getByRole('listitem').first()).toContainText(
      `${hub1} → ${hub2}`,
    );
    await expect(fleet.hubSection(hub1).getByText('Sem trotinetes.')).toBeVisible();

    await fleet.chooseSubfleet(OTHER_SUBFLEET);
    await expect(fleet.hubSection(hub2).getByRole('listitem')).toHaveText(`${code} (disponível)`);
  },
);
