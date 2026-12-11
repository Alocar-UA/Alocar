import type { Locator, Page } from '@playwright/test';

/** US14: the franchisee's tariff page (/franqueado/tarifa). */
export class TariffPage {
  readonly inForce: Locator;
  readonly rate: Locator;
  readonly fine: Locator;
  readonly status: Locator;
  readonly alert: Locator;

  constructor(private readonly page: Page) {
    this.inForce = page.getByText(/^Em vigor:/);
    this.rate = page.getByLabel('Tarifa por minuto (cêntimos)');
    this.fine = page.getByLabel('Coima por minuto de atraso (cêntimos)');
    this.status = page.getByRole('status');
    this.alert = page.getByRole('alert');
  }

  async open() {
    await this.page
      .getByRole('navigation', { name: 'Páginas' })
      .getByRole('link', { name: 'Tarifa' })
      .click();
  }

  async define(rateCents: string, fineCents: string) {
    await this.rate.fill(rateCents);
    await this.fine.fill(fineCents);
    await this.page.getByRole('button', { name: 'Guardar tarifa' }).click();
  }
}
