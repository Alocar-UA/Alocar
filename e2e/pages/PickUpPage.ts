import type { Locator, Page } from '@playwright/test';

export class PickUpPage {
  readonly total: Locator;
  readonly fine: Locator;
  readonly confirmation: Locator;
  readonly error: Locator;
  readonly noScooters: Locator;
  readonly payButton: Locator;
  readonly currentUseLink: Locator;

  constructor(private readonly page: Page) {
    this.total = page.getByText(/^Total a pagar:/);
    this.fine = page.getByText(/^Coima de/);
    this.confirmation = page.getByRole('status');
    this.error = page.getByRole('alert');
    this.noScooters = page.getByText('Não há trotinetes livres neste hub.');
    this.payButton = page.getByRole('button', { name: 'Pagar e levantar' });
    this.currentUseLink = page.getByRole('link', { name: 'Ver utilização em curso' });
  }

  async goto() {
    await this.page.goto('/levantar');
  }

  async chooseHub(name: string) {
    await this.page
      .getByRole('combobox', { name: 'Hub', exact: true })
      .selectOption({ label: name });
  }

  scooter(code: string) {
    return this.page.getByRole('group', { name: 'Trotinete' }).getByRole('radio', { name: code });
  }

  async chooseScooter(code: string) {
    await this.scooter(code).check();
  }

  async setDuration(minutes: number) {
    await this.page.getByLabel('Duração (minutos)').fill(String(minutes));
  }

  async pay() {
    await this.payButton.click();
  }
}
