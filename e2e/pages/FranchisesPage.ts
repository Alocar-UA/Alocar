import type { Locator, Page } from '@playwright/test';

export class FranchisesPage {
  readonly list: Locator;
  readonly status: Locator;
  readonly activationLink: Locator;

  constructor(private readonly page: Page) {
    this.list = page.getByRole('list', { name: 'Franquias' });
    this.status = page.getByRole('status');
    this.activationLink = page.getByLabel('Link de ativação');
  }

  async register(city: string, holderEmail: string) {
    await this.page.getByLabel('Cidade').fill(city);
    await this.page.getByLabel('Email do titular').fill(holderEmail);
    await this.page.getByRole('button', { name: 'Registar', exact: true }).click();
  }
}
