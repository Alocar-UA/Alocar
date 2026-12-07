import type { Locator, Page } from '@playwright/test';

export class AppShell {
  readonly menu: Locator;

  constructor(private readonly page: Page) {
    this.menu = page.getByRole('navigation', { name: 'Páginas' });
  }

  menuLinks() {
    return this.menu.getByRole('link').allInnerTexts();
  }

  async signOut() {
    await this.page.getByRole('button', { name: 'Sair' }).click();
  }

  heading(name: string) {
    return this.page.getByRole('heading', { level: 2, name });
  }
}
