import { expect, test } from '@playwright/test';
import { AppShell } from '../pages/AppShell';
import { LoginPage } from '../pages/LoginPage';
import { DEMO, type Role } from '../support/accounts';
import { demoPassword } from '../support/env';
import { task } from '../support/story';

const ROLES: { role: Role; url: string; heading: string; menu: string[] }[] = [
  {
    role: 'resident',
    url: '/',
    heading: 'Hubs',
    menu: ['Hubs', 'Levantar', 'Utilização em curso', 'Histórico', 'Reportar avaria'],
  },
  {
    role: 'manager',
    url: '/',
    heading: 'Hubs',
    menu: ['Hubs', 'Horário do hub', 'Mapa', 'Manutenção', 'Link de adesão'],
  },
  {
    role: 'franchisee',
    url: '/franqueado/frota',
    heading: 'Frota da franquia',
    menu: ['Hubs', 'Horário do hub', 'Frota', 'Tarifa', 'Mapa', 'Indicadores', 'Manutenção'],
  },
  {
    role: 'franchisor',
    url: '/franqueador/franquias',
    heading: 'Franquias',
    menu: ['Franquias', 'Rede', 'Indicadores'],
  },
];

for (const { role, url, heading, menu } of ROLES) {
  test(
    `the ${role} signs in and lands on the home page of the role`,
    task('SCRUM-361'),
    async ({ page }) => {
      const login = new LoginPage(page);
      const shell = new AppShell(page);

      await login.goto();
      await login.signIn(DEMO[role].email, demoPassword());

      await expect(page).toHaveURL(url);
      await expect(shell.heading(heading)).toBeVisible();
      await expect(shell.menu.getByRole('link')).toHaveText(menu);
    },
  );
}

test(
  'a wrong password shows an error and stays on the sign-in page',
  task('SCRUM-361'),
  async ({ page }) => {
    const login = new LoginPage(page);

    await login.goto();
    await login.signIn(DEMO.resident.email, 'not-the-password');

    await expect(login.error).toHaveText('Email ou password inválidos');
    await expect(page).toHaveURL('/entrar');
  },
);

test(
  'without a session a protected page asks to sign in and then returns to it',
  task('SCRUM-361'),
  async ({ page }) => {
    const login = new LoginPage(page);

    await page.goto('/franqueado/frota');
    await expect(page).toHaveURL('/entrar');

    await login.signIn(DEMO.franchisee.email, demoPassword());

    await expect(page).toHaveURL('/franqueado/frota');
    await expect(new AppShell(page).heading('Frota da franquia')).toBeVisible();
  },
);

test('a resident is denied the franchise fleet page', task('SCRUM-361'), async ({ page }) => {
  const login = new LoginPage(page);

  await login.goto();
  await login.signIn(DEMO.resident.email, demoPassword());
  await expect(page).toHaveURL('/');

  await page.goto('/franqueado/frota');

  await expect(page.getByRole('alert')).toHaveText('Sem permissão');
});

test('signing out ends the session', task('SCRUM-361'), async ({ page }) => {
  const login = new LoginPage(page);
  const shell = new AppShell(page);

  await login.goto();
  await login.signIn(DEMO.franchisee.email, demoPassword());
  await expect(page).toHaveURL('/franqueado/frota');

  await shell.signOut();
  await expect(page).toHaveURL('/entrar');

  await page.goto('/');
  await expect(page).toHaveURL('/entrar');
});
