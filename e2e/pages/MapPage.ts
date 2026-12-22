import type { Locator, Page } from '@playwright/test';

/** US12: the live map of the franchisee (/franqueado/mapa) or of the manager (/gestor/mapa). */
export class MapPage {
  readonly alerts: Locator;
  readonly scooters: Locator;
  readonly status: Locator;
  readonly mapAttribution: Locator;

  constructor(private readonly page: Page) {
    this.alerts = page.getByRole('table', { name: 'Alertas abertos' });
    this.scooters = page.getByRole('table', { name: 'Trotinetes da frota' });
    this.status = page.getByRole('status');
    this.mapAttribution = page.getByRole('link', { name: 'OpenStreetMap' });
  }

  /** The map tiles come from the internet; tests do without them. */
  async withoutTiles() {
    await this.page.route('https://tile.openstreetmap.org/**', (route) => route.abort());
  }

  async open() {
    await this.page
      .getByRole('navigation', { name: 'Páginas' })
      .getByRole('link', { name: 'Mapa' })
      .click();
  }

  alertOf(code: string) {
    return this.alerts
      .getByRole('row')
      .filter({ has: this.page.getByRole('rowheader', { name: code }) });
  }

  scooter(code: string) {
    return this.scooters
      .getByRole('row')
      .filter({ has: this.page.getByRole('rowheader', { name: code }) });
  }

  /** The column «Última leitura» of the scooter: a time, or «Sem leituras». */
  lastReadingOf(code: string) {
    return this.scooter(code).getByRole('cell').last();
  }

  routeOf(code: string) {
    return this.page.getByText(`Percurso da ${code} desde o alerta`);
  }

  async act(code: string, action: string) {
    await this.alertOf(code).getByRole('button', { name: action }).click();
  }
}
