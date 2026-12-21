import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { AppShell } from '../pages/AppShell';
import { CurrentUsePage } from '../pages/CurrentUsePage';
import { FranchisesPage } from '../pages/FranchisesPage';
import { HistoryPage } from '../pages/HistoryPage';
import { HubsPage } from '../pages/HubsPage';
import { JoinPage } from '../pages/JoinPage';
import { LoginPage } from '../pages/LoginPage';
import { NetworkPage } from '../pages/NetworkPage';
import { PickUpPage } from '../pages/PickUpPage';
import { ReportFaultPage } from '../pages/ReportFaultPage';
import { TariffPage } from '../pages/TariffPage';
import { DEMO } from '../support/accounts';
import { demoPassword } from '../support/env';
import { newResidentWithScooter } from '../support/resident';
import { story, task } from '../support/story';

async function violationsOf(page: Page) {
  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa']).analyze();
  return results.violations;
}

async function signIn(page: Page, email: string) {
  const login = new LoginPage(page);
  await login.goto();
  await login.signIn(email, demoPassword());
}

test('the sign-in page has no axe violations', task('SCRUM-359'), async ({ page }) => {
  await new LoginPage(page).goto();
  await expect(page.getByRole('button', { name: 'Entrar' })).toBeVisible();

  expect(await violationsOf(page)).toEqual([]);
});

test('the sign-up page has no axe violations', story('SCRUM-89'), async ({ page }) => {
  await new JoinPage(page).goto('x');
  await expect(page.getByRole('button', { name: 'Criar conta' })).toBeVisible();

  expect(await violationsOf(page)).toEqual([]);
});

test('the hub list has no axe violations', task('SCRUM-359'), async ({ page }) => {
  await signIn(page, DEMO.resident.email);
  await expect(new AppShell(page).heading('Hubs')).toBeVisible();
  await expect(new HubsPage(page).list).toBeVisible();

  expect(await violationsOf(page)).toEqual([]);
});

test('the pick-up page has no axe violations', story('SCRUM-91'), async ({ page, request }) => {
  const resident = await newResidentWithScooter(request);
  const login = new LoginPage(page);
  await login.goto();
  await login.signIn(resident.email, resident.password);
  await expect(new AppShell(page).heading('Hubs')).toBeVisible();
  const pickUp = new PickUpPage(page);
  await pickUp.goto();
  await pickUp.chooseHub(resident.hubName);
  await expect(pickUp.scooter(resident.scooterCode)).toBeVisible();
  await expect(pickUp.total).toBeVisible();

  expect(await violationsOf(page)).toEqual([]);
});

test(
  'the use in progress page has no axe violations',
  story('SCRUM-92'),
  async ({ page, request }) => {
    const resident = await newResidentWithScooter(request);
    const login = new LoginPage(page);
    await login.goto();
    await login.signIn(resident.email, resident.password);
    await expect(new AppShell(page).heading('Hubs')).toBeVisible();
    const pickUp = new PickUpPage(page);
    await pickUp.goto();
    await pickUp.chooseHub(resident.hubName);
    await pickUp.chooseScooter(resident.scooterCode);
    await pickUp.pay();
    await expect(pickUp.confirmation).toBeVisible();
    const currentUse = new CurrentUsePage(page);
    await currentUse.goto();
    await expect(currentUse.returnButton(resident.hubName)).toBeVisible();

    expect(await violationsOf(page)).toEqual([]);
  },
);

test('the history page has no axe violations', story('SCRUM-94'), async ({ page, request }) => {
  const resident = await newResidentWithScooter(request);
  const login = new LoginPage(page);
  await login.goto();
  await login.signIn(resident.email, resident.password);
  await expect(new AppShell(page).heading('Hubs')).toBeVisible();
  const pickUp = new PickUpPage(page);
  await pickUp.goto();
  await pickUp.chooseHub(resident.hubName);
  await pickUp.chooseScooter(resident.scooterCode);
  await pickUp.pay();
  await expect(pickUp.confirmation).toBeVisible();
  const history = new HistoryPage(page);
  await history.goto();
  await expect(history.rows(history.uses)).toHaveCount(1);
  await expect(history.rows(history.payments)).toHaveCount(1);

  expect(await violationsOf(page)).toEqual([]);
});

test(
  'the fault report page has no axe violations',
  story('SCRUM-95'),
  async ({ page, request }) => {
    const resident = await newResidentWithScooter(request);
    const login = new LoginPage(page);
    await login.goto();
    await login.signIn(resident.email, resident.password);
    await expect(new AppShell(page).heading('Hubs')).toBeVisible();
    const fault = new ReportFaultPage(page);
    await fault.goto();
    await fault.chooseHub(resident.hubName);
    await expect(fault.scooter(resident.scooterCode)).toBeVisible();

    expect(await violationsOf(page)).toEqual([]);
  },
);

test('the opening hours form has no axe violations', task('SCRUM-359'), async ({ page }) => {
  await signIn(page, DEMO.manager.email);
  await page
    .getByRole('navigation', { name: 'Páginas' })
    .getByRole('link', { name: 'Horário do hub' })
    .click();
  await expect(new AppShell(page).heading('Horário do hub')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Guardar horário' })).toBeVisible();

  expect(await violationsOf(page)).toEqual([]);
});

test('the fleet page has no axe violations', task('SCRUM-359'), async ({ page }) => {
  await signIn(page, DEMO.franchisee.email);
  await expect(page).toHaveURL(/\/franqueado\/frota$/);
  await expect(new AppShell(page).heading('Frota da franquia')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Registar hub' })).toBeVisible();
  await expect(page.getByLabel('Link de adesão')).toBeVisible();

  expect(await violationsOf(page)).toEqual([]);
});

// Only opens the page and saves nothing: the demo franchise keeps the tariff the pick-up tests expect.
test('the tariff form has no axe violations', task('SCRUM-359'), async ({ page }) => {
  await signIn(page, DEMO.franchisee.email);
  const tariff = new TariffPage(page);
  await tariff.open();
  await expect(new AppShell(page).heading('Tarifa da franquia')).toBeVisible();
  await expect(tariff.rate).toBeVisible();

  expect(await violationsOf(page)).toEqual([]);
});

test('the franchises page has no axe violations', task('SCRUM-359'), async ({ page }) => {
  await signIn(page, DEMO.franchisor.email);
  await expect(new AppShell(page).heading('Franquias')).toBeVisible();
  await expect(new FranchisesPage(page).list).toBeVisible();

  expect(await violationsOf(page)).toEqual([]);
});

test('the indicators table has no axe violations', task('SCRUM-1113'), async ({ page }) => {
  await signIn(page, DEMO.franchisee.email);
  await new AppShell(page).menu.getByRole('link', { name: 'Indicadores' }).click();
  await expect(new AppShell(page).heading('Indicadores da franquia')).toBeVisible();
  await expect(page.getByRole('table')).toBeVisible();

  expect(await violationsOf(page)).toEqual([]);
});

test('the maintenance tickets page has no axe violations', task('SCRUM-1113'), async ({ page }) => {
  await signIn(page, DEMO.franchisee.email);
  await new AppShell(page).menu.getByRole('link', { name: 'Manutenção' }).click();
  await expect(new AppShell(page).heading('Tickets de manutenção')).toBeVisible();
  await expect(page.getByRole('table', { name: 'Tickets de manutenção abertos' })).toBeVisible();

  expect(await violationsOf(page)).toEqual([]);
});

test('the join link page has no axe violations', task('SCRUM-1113'), async ({ page }) => {
  await signIn(page, DEMO.manager.email);
  await new AppShell(page).menu.getByRole('link', { name: 'Link de adesão' }).click();
  await expect(new AppShell(page).heading('Link de adesão')).toBeVisible();
  await expect(page.getByLabel('Link de adesão')).toBeVisible();

  expect(await violationsOf(page)).toEqual([]);
});

test('the network page has no axe violations', story('SCRUM-105'), async ({ page }) => {
  await signIn(page, DEMO.franchisor.email);
  const network = new NetworkPage(page);
  await network.open();
  await expect(new AppShell(page).heading('Indicadores da rede')).toBeVisible();
  await expect(network.table).toBeVisible();

  expect(await violationsOf(page)).toEqual([]);
});
