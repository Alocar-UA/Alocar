import type { Locator, Page } from '@playwright/test';

const DAY_LABELS = [
  'Segunda-feira',
  'Terça-feira',
  'Quarta-feira',
  'Quinta-feira',
  'Sexta-feira',
  'Sábado',
  'Domingo',
];

export class HubHoursPage {
  readonly status: Locator;
  readonly alert: Locator;
  readonly allDay: Locator;

  constructor(private readonly page: Page) {
    this.status = page.getByRole('status');
    this.alert = page.getByRole('alert');
    this.allDay = page.getByLabel('Aberto 24 horas');
  }

  async chooseHub(name: string) {
    await this.page.getByLabel('Hub', { exact: true }).selectOption({ label: name });
  }

  async setDays(days: string[]) {
    const fieldset = this.page.getByRole('group', { name: 'Dias de funcionamento' });
    for (const label of DAY_LABELS) {
      await fieldset.getByLabel(label).setChecked(days.includes(label));
    }
  }

  async setHours(open: string, close: string) {
    await this.allDay.uncheck();
    await this.page.getByLabel('Abre às').fill(open);
    await this.page.getByLabel('Fecha às').fill(close);
  }

  async save() {
    await this.page.getByRole('button', { name: 'Guardar horário' }).click();
  }
}
