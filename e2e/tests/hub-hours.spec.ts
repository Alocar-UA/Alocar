import { expect, test, type Page } from '@playwright/test';
import { HubHoursPage } from '../pages/HubHoursPage';
import { HubsPage } from '../pages/HubsPage';
import { LoginPage } from '../pages/LoginPage';
import { DEMO } from '../support/accounts';
import { apiAs, myFranchiseId, registerHub, subfleetIdByName } from '../support/api';
import { demoPassword } from '../support/env';
import { story } from '../support/story';
import { unique } from '../support/unique';

let hubName: string;

test.beforeEach(async ({ request }) => {
  hubName = `Hub E2E ${unique()}`;
  const franchisee = await apiAs(request, DEMO.franchisee.email, demoPassword());
  const franchiseId = await myFranchiseId(franchisee);
  const subfleetId = await subfleetIdByName(
    franchisee,
    franchiseId,
    'Residencial Quinta das Acácias',
  );
  await registerHub(franchisee, subfleetId, { name: hubName, block: 'E2E', capacity: 5 });
});

async function openHubHours(page: Page) {
  const login = new LoginPage(page);
  await login.goto();
  await login.signIn(DEMO.manager.email, demoPassword());
  await page
    .getByRole('navigation', { name: 'Páginas' })
    .getByRole('link', { name: 'Horário do hub' })
    .click();
  const hours = new HubHoursPage(page);
  await hours.chooseHub(hubName);
  return hours;
}

test(
  'the manager sets the opening hours and the resident sees them',
  story('SCRUM-97', 'SCRUM-90'),
  async ({ page, browser }) => {
    const hours = await openHubHours(page);

    await hours.setDays([
      'Segunda-feira',
      'Terça-feira',
      'Quarta-feira',
      'Quinta-feira',
      'Sexta-feira',
    ]);
    await hours.setHours('08:00', '20:00');
    await hours.save();

    const schedule = 'aberto das 08:00 às 20:00 (seg, ter, qua, qui, sex)';
    await expect(hours.status).toHaveText(`Horário guardado: ${schedule}`);

    const residentContext = await browser.newContext();
    try {
      const residentPage = await residentContext.newPage();
      const login = new LoginPage(residentPage);
      await login.goto();
      await login.signIn(DEMO.resident.email, demoPassword());
      await expect(new HubsPage(residentPage).hub(hubName)).toContainText(schedule);
    } finally {
      await residentContext.close();
    }
  },
);

test(
  'the manager is asked for the hours unless the hub is open 24 hours',
  story('SCRUM-97'),
  async ({ page }) => {
    const hours = await openHubHours(page);

    await hours.allDay.uncheck();
    await hours.save();

    await expect(hours.alert).toHaveText(
      'Não foi possível guardar o horário: Indique a hora de abertura e a de fecho, ou marque «Aberto 24 horas».',
    );
  },
);

test(
  'the manager sets a hub back to open 24 hours and the resident sees it',
  story('SCRUM-97', 'SCRUM-90'),
  async ({ page, browser }) => {
    const hours = await openHubHours(page);
    await hours.setHours('08:00', '20:00');
    await hours.save();
    await expect(hours.status).toHaveText('Horário guardado: aberto das 08:00 às 20:00');

    await hours.setDays([
      'Segunda-feira',
      'Terça-feira',
      'Quarta-feira',
      'Quinta-feira',
      'Sexta-feira',
      'Sábado',
      'Domingo',
    ]);
    await hours.allDay.check();
    await hours.save();

    await expect(hours.status).toHaveText('Horário guardado: sempre aberto');

    const residentContext = await browser.newContext();
    try {
      const residentPage = await residentContext.newPage();
      const login = new LoginPage(residentPage);
      await login.goto();
      await login.signIn(DEMO.resident.email, demoPassword());
      await expect(new HubsPage(residentPage).hub(hubName)).toContainText('aberto 24 horas');
    } finally {
      await residentContext.close();
    }
  },
);
