import type { Locator, Page } from '@playwright/test';

export class FleetPage {
  readonly status: Locator;
  readonly invitationStatus: Locator;
  readonly transferHistory: Locator;
  readonly activationLink: Locator;
  readonly noSubfleets: Locator;
  readonly joinLink: Locator;

  constructor(private readonly page: Page) {
    // The activation link also renders a role=status paragraph; keep the two apart.
    this.status = page.getByRole('status').filter({ hasNotText: 'Envie este link' });
    this.invitationStatus = page.getByRole('status').filter({ hasText: 'Envie este link' });
    this.activationLink = page.getByLabel('Link de ativação');
    this.noSubfleets = page.getByText('Esta franquia ainda não tem subfrotas.');
    this.joinLink = page.getByLabel('Link de adesão');
    this.transferHistory = page.getByRole('list', { name: 'Histórico de transferências' });
  }

  async goto() {
    await this.page.goto('/franqueado/frota');
  }

  async chooseSubfleet(name: string) {
    await this.page.getByLabel('Subfrota', { exact: true }).selectOption({ label: name });
  }

  async createSubfleet(name: string) {
    await this.page.getByLabel('Nome da subfrota').fill(name);
    await this.page.getByRole('button', { name: 'Criar subfrota' }).click();
  }

  async generateJoinLink() {
    await this.page.getByRole('button', { name: 'Gerar link novo' }).click();
  }

  async disableJoinLink() {
    await this.page.getByRole('button', { name: 'Desativar link' }).click();
  }

  async registerHub(name: string, block: string, capacity: number) {
    await this.page.getByLabel('Nome do hub').fill(name);
    await this.page.getByLabel('Bloco', { exact: true }).fill(block);
    await this.page.getByLabel('Capacidade').fill(String(capacity));
    await this.page.getByRole('button', { name: 'Registar hub' }).click();
  }

  hubSection(name: string) {
    return this.page.getByRole('region', { name, exact: true });
  }

  async addScooter(hubName: string) {
    await this.hubSection(hubName).getByRole('button', { name: 'Adicionar trotinete' }).click();
  }

  async transfer(scooterCode: string, targetHubLabel: string) {
    await this.page.getByLabel('Trotinete', { exact: true }).selectOption({ label: scooterCode });
    await this.page.getByLabel('Hub de destino').selectOption({ label: targetHubLabel });
    await this.page.getByRole('button', { name: 'Transferir', exact: true }).click();
  }

  async inviteManager(subfleetName: string, email: string) {
    await this.page.getByLabel('Subfrota do gestor').selectOption({ label: subfleetName });
    await this.page.getByLabel('Email do gestor').fill(email);
    await this.page.getByRole('button', { name: 'Convidar' }).click();
  }
}
