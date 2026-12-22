import type { Locator, Page } from '@playwright/test';

export class CurrentUsePage {
  readonly confirmation: Locator;
  readonly error: Locator;
  readonly noActiveUse: Locator;
  /** How the use ends: there is no button for it. */
  readonly lockToFinish: Locator;
  /** The values of the use in progress: scooter, hub, start, expected end and amount paid. */
  readonly details: Locator;

  constructor(private readonly page: Page) {
    this.confirmation = page.getByRole('status');
    this.error = page.getByRole('alert');
    this.noActiveUse = page.getByText('Não tem nenhuma utilização em curso.');
    this.lockToFinish = page.getByText(/^Tranque a trotinete no .+ para terminar a utilização\./);
    this.details = page.getByRole('definition');
  }

  async goto() {
    await this.page.goto('/utilizacao');
  }
}
