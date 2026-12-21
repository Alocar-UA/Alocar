import type { Locator, Page } from '@playwright/test';

/** US13: the open maintenance tickets of the franchise (/franqueado/manutencao). */
export class MaintenancePage {
  readonly tickets: Locator;
  readonly status: Locator;

  constructor(private readonly page: Page) {
    this.tickets = page.getByRole('table', { name: 'Tickets de manutenção abertos' });
    this.status = page.getByRole('status');
  }

  async open() {
    await this.page
      .getByRole('navigation', { name: 'Páginas' })
      .getByRole('link', { name: 'Manutenção' })
      .click();
  }

  ticketOf(code: string) {
    return this.tickets.getByRole('row').filter({ hasText: code });
  }

  async close(code: string) {
    await this.ticketOf(code).getByRole('button', { name: 'Fechar ticket' }).click();
  }
}
