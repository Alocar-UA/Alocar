import type { Locator, Page } from '@playwright/test';

export class HistoryPage {
  readonly uses: Locator;
  readonly payments: Locator;
  readonly noUses: Locator;
  readonly noPayments: Locator;
  readonly error: Locator;

  constructor(private readonly page: Page) {
    this.uses = page.getByRole('table', { name: 'Utilizações' });
    this.payments = page.getByRole('table', { name: 'Pagamentos' });
    this.noUses = page.getByText('Ainda não fez nenhuma utilização.');
    this.noPayments = page.getByText('Ainda não tem pagamentos.');
    this.error = page.getByRole('alert');
  }

  async goto() {
    await this.page.goto('/historico');
  }

  /** The body rows of a table (the first row holds the column headers). */
  rows(table: Locator) {
    return table.getByRole('row').filter({ has: this.page.getByRole('cell') });
  }

  /** The cells of one body row of a table, counting from 0. */
  cells(table: Locator, row: number) {
    return this.rows(table).nth(row).getByRole('cell');
  }
}
