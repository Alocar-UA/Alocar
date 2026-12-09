import type { Locator, Page } from '@playwright/test';

export class CurrentUsePage {
  readonly confirmation: Locator;
  readonly error: Locator;
  readonly noActiveUse: Locator;
  /** The values of the use in progress: scooter, hub, start, expected end and amount paid. */
  readonly details: Locator;

  constructor(private readonly page: Page) {
    this.confirmation = page.getByRole('status');
    this.error = page.getByRole('alert');
    this.noActiveUse = page.getByText('Não tem nenhuma utilização em curso.');
    this.details = page.getByRole('definition');
  }

  async goto() {
    await this.page.goto('/utilizacao');
  }

  returnButton(hubName: string) {
    return this.page.getByRole('button', { name: `Devolver no ${hubName}` });
  }

  async returnAt(hubName: string) {
    await this.returnButton(hubName).click();
  }
}
