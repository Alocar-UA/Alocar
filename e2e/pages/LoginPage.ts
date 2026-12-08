import type { Locator, Page } from '@playwright/test';

export class LoginPage {
  readonly error: Locator;
  readonly activatedNotice: Locator;

  constructor(private readonly page: Page) {
    this.error = page.getByRole('alert');
    this.activatedNotice = page.getByText('Conta ativada. Já pode entrar.');
  }

  async goto() {
    await this.page.goto('/entrar');
  }

  async signIn(email: string, password: string) {
    await this.page.getByLabel('Email').fill(email);
    await this.page.getByLabel('Password').fill(password);
    await this.page.getByRole('button', { name: 'Entrar' }).click();
  }
}
