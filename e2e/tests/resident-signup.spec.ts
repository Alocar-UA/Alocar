import { expect, test } from '@playwright/test';
import { AppShell } from '../pages/AppShell';
import { JoinPage } from '../pages/JoinPage';
import { LoginPage } from '../pages/LoginPage';
import { DEMO } from '../support/accounts';
import { apiAs, createSubfleet, generateJoinLink, myFranchiseId } from '../support/api';
import { demoPassword } from '../support/env';
import { story } from '../support/story';
import { newPassword, unique } from '../support/unique';

test(
  'a resident creates an account through the join link and signs in',
  story('SCRUM-89'),
  async ({ page, request }) => {
    const id = unique();
    const subfleetName = `Residência E2E ${id}`;
    const name = `Residente E2E ${id}`;
    const email = `residente.${id}@exemplo.pt`;
    const password = newPassword();

    const franchisee = await apiAs(request, DEMO.franchisee.email, demoPassword());
    const subfleet = await createSubfleet(
      franchisee,
      await myFranchiseId(franchisee),
      subfleetName,
    );
    const token = await generateJoinLink(franchisee, subfleet.id);

    const join = new JoinPage(page);
    await join.goto(token);
    await expect(page).toHaveURL(/\/aderir$/);
    await join.signUp(name, email, password);
    await expect(join.created(subfleetName)).toBeVisible();

    await join.signInLink.click();
    await expect(page).toHaveURL(/\/entrar$/);
    await new LoginPage(page).signIn(email, password);

    await expect(page).toHaveURL(/\/$/);
    const shell = new AppShell(page);
    await expect(shell.heading('Hubs')).toBeVisible();
    await expect(shell.menu.getByRole('link')).toHaveText([
      'Hubs',
      'Levantar',
      'Utilização em curso',
      'Histórico',
      'Reportar avaria',
    ]);
    await expect(page.getByText(`${email} · ${name}`)).toBeVisible();
  },
);

test('a join link that does not exist is refused', story('SCRUM-89'), async ({ page }) => {
  const join = new JoinPage(page);
  await join.goto(`inexistente-${unique()}`);
  await join.signUp(`Residente E2E ${unique()}`, `residente.${unique()}@exemplo.pt`, newPassword());

  await expect(join.error).toHaveText('Link de adesão inválido');
});
