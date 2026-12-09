import { expect, test } from '@playwright/test';
import { HubsPage } from '../pages/HubsPage';
import { LoginPage } from '../pages/LoginPage';
import { DEMO } from '../support/accounts';
import { addScooter, apiAs, myFranchiseId, registerHub, subfleetIdByName } from '../support/api';
import { demoPassword } from '../support/env';
import { story } from '../support/story';
import { unique } from '../support/unique';

test(
  'a resident sees how many scooters are free in each hub of the subfleet and its hours',
  story('SCRUM-90'),
  async ({ page, request }) => {
    // Hubs of our own, so the counts do not depend on the demo data or on other tests.
    const id = unique();
    const twoFree = `Hub E2E ${id}-dois`;
    const empty = `Hub E2E ${id}-vazio`;
    const franchisee = await apiAs(request, DEMO.franchisee.email, demoPassword());
    const franchiseId = await myFranchiseId(franchisee);
    const subfleetId = await subfleetIdByName(
      franchisee,
      franchiseId,
      'Residencial Quinta das Acácias',
    );
    const hub = await registerHub(franchisee, subfleetId, {
      name: twoFree,
      block: 'E2E',
      capacity: 5,
    });
    await addScooter(franchisee, hub.id);
    await addScooter(franchisee, hub.id);
    await registerHub(franchisee, subfleetId, { name: empty, block: 'E2E', capacity: 5 });

    const login = new LoginPage(page);
    const hubs = new HubsPage(page);
    await login.goto();
    await login.signIn(DEMO.resident.email, demoPassword());

    await expect(page).toHaveURL('/');
    await expect(hubs.hub(twoFree)).toHaveText(`${twoFree} — 2 trotinetes livres, aberto 24 horas`);
    await expect(hubs.hub(empty)).toHaveText(`${empty} — 0 trotinetes livres, aberto 24 horas`);
  },
);
