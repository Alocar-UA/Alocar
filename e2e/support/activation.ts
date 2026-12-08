import { expect, type Browser, type Page } from '@playwright/test';
import { ActivatePage } from '../pages/ActivatePage';
import { LoginPage } from '../pages/LoginPage';
import { newPassword } from './unique';

/**
 * Another person, in a fresh browser context without a session: opens the activation link,
 * sets a password, signs in. The context is closed even when an assertion fails.
 */
export async function activateAndSignIn(
  browser: Browser,
  link: string,
  email: string,
  check: (page: Page) => Promise<void>,
) {
  const context = await browser.newContext();
  try {
    const page = await context.newPage();
    await page.goto(link);
    await expect(page).toHaveURL(/\/ativar$/);
    const password = newPassword();
    await new ActivatePage(page).activate(password);
    await expect(page).toHaveURL(/\/entrar$/);
    const login = new LoginPage(page);
    await expect(login.activatedNotice).toBeVisible();
    await login.signIn(email, password);
    await check(page);
  } finally {
    await context.close();
  }
}
