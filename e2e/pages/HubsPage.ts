import type { Locator, Page } from '@playwright/test';

export class HubsPage {
  readonly list: Locator;

  constructor(private readonly page: Page) {
    this.list = page.getByRole('list', { name: 'Hubs' });
  }

  hub(name: string) {
    return this.list
      .getByRole('listitem')
      .filter({ has: this.page.getByText(name, { exact: true }) });
  }
}
