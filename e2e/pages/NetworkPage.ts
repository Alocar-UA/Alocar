import type { Locator, Page } from '@playwright/test';

/** US17: the franchisor's comparison of the franchises (/franqueador/rede). */
export class NetworkPage {
  readonly table: Locator;

  constructor(private readonly page: Page) {
    this.table = page.getByRole('table', { name: /^Indicadores da rede de / });
  }

  async open() {
    await this.page
      .getByRole('navigation', { name: 'Páginas' })
      .getByRole('link', { name: 'Rede' })
      .click();
  }

  /** The cells after the city of the franchise's row. */
  cellsOf(city: string): Locator {
    return this.table
      .getByRole('row')
      .filter({ has: this.page.getByRole('rowheader', { name: city, exact: true }) })
      .getByRole('cell');
  }
}
