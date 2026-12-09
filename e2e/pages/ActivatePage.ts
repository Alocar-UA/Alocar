import type { Page } from '@playwright/test';

export class ActivatePage {
  constructor(private readonly page: Page) {}

  async activate(password: string) {
    await this.page.getByLabel('Password', { exact: true }).fill(password);
    await this.page.getByLabel('Confirmar password').fill(password);
    await this.page.getByRole('button', { name: 'Ativar' }).click();
  }
}
