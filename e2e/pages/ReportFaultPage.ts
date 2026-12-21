import type { Locator, Page } from '@playwright/test';

export class ReportFaultPage {
  readonly confirmation: Locator;
  readonly error: Locator;
  readonly noScooters: Locator;
  readonly description: Locator;
  readonly reportButton: Locator;

  constructor(private readonly page: Page) {
    this.confirmation = page.getByRole('status');
    this.error = page.getByRole('alert');
    this.noScooters = page.getByText('Não há trotinetes disponíveis neste hub.');
    this.description = page.getByLabel('O que se passa com a trotinete?');
    this.reportButton = page.getByRole('button', { name: 'Reportar avaria' });
  }

  async goto() {
    await this.page.goto('/avaria');
  }

  async chooseHub(name: string) {
    await this.page
      .getByRole('combobox', { name: 'Hub', exact: true })
      .selectOption({ label: name });
  }

  scooter(code: string) {
    return this.page.getByRole('group', { name: 'Trotinete' }).getByRole('radio', { name: code });
  }

  async report(scooterCode: string, description: string) {
    await this.scooter(scooterCode).check();
    await this.description.fill(description);
    await this.reportButton.click();
  }
}
