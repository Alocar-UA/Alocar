import type { Locator, Page } from '@playwright/test';

export class JoinPage {
  readonly error: Locator;
  readonly signInLink: Locator;

  constructor(private readonly page: Page) {
    this.error = page.getByRole('alert');
    this.signInLink = page.getByRole('link', { name: 'Entrar' });
  }

  async goto(token: string) {
    await this.page.goto(`/aderir?token=${encodeURIComponent(token)}`);
  }

  created(subfleetName: string) {
    return this.page.getByText(`Conta criada na residência ${subfleetName}.`);
  }

  async signUp(name: string, email: string, password: string) {
    await this.page.getByLabel('Nome').fill(name);
    await this.page.getByLabel('Email').fill(email);
    await this.page.getByLabel('Password', { exact: true }).fill(password);
    await this.page.getByLabel('Confirmar password').fill(password);
    await this.page.getByRole('button', { name: 'Criar conta' }).click();
  }
}
