import type { Locator, Page } from '@playwright/test';

export class ActivatePage {
  readonly error: Locator;

  constructor(private readonly page: Page) {
    this.error = page.getByRole('alert');
  }

  async activate(password: string) {
    await this.page.getByLabel('Password', { exact: true }).fill(password);
    await this.page.getByLabel('Confirmar password').fill(password);
    await this.page.getByRole('button', { name: 'Ativar' }).click();
  }
}
