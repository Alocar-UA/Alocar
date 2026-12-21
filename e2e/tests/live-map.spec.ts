import AxeBuilder from '@axe-core/playwright';
import { expect, test, type APIRequestContext, type Page } from '@playwright/test';
import { AppShell } from '../pages/AppShell';
import { LoginPage } from '../pages/LoginPage';
import { MaintenancePage } from '../pages/MaintenancePage';
import { MapPage } from '../pages/MapPage';
import { DEMO } from '../support/accounts';
import { addScooter, apiAs, createSubfleet, myFranchiseId, registerHub } from '../support/api';
import { demoPassword } from '../support/env';
import { links, story } from '../support/story';
import { north, telemetry, untilTheBackendReadsTelemetry, type Place } from '../support/telemetry';
import { unique } from '../support/unique';

/** A hub of its own for each test, on the map, away from the seeded ones. */
const HUB: Place = { lat: 40.645, lon: -8.645 };

/** Through the API: a new residence with a hub on the map and one scooter, which the simulator ignores. */
async function scooterOnTheMap(request: APIRequestContext) {
  const id = unique();
  const franchisee = await apiAs(request, DEMO.franchisee.email, demoPassword());
  const franchiseId = await myFranchiseId(franchisee);
  await untilTheBackendReadsTelemetry(
    async () =>
      (await franchisee.get(`/api/v1/franchises/${franchiseId}/scooter-positions`)) as {
        scooterCode: string;
        recordedAt: string | null;
      }[],
  );
  const subfleet = await createSubfleet(franchisee, franchiseId, `Residência Mapa ${id}`);
  const hub = await registerHub(franchisee, subfleet.id, {
    name: `Hub Mapa ${id}`,
    block: 'M',
    capacity: 2,
    latitude: HUB.lat,
    longitude: HUB.lon,
  });
  return (await addScooter(franchisee, hub.id)).code;
}

/** The backend reads the fault from the broker, so its ticket takes a moment to open. */
async function untilTheTicketIsOpen(request: APIRequestContext, code: string) {
  const franchisee = await apiAs(request, DEMO.franchisee.email, demoPassword());
  const franchiseId = await myFranchiseId(franchisee);
  await expect
    .poll(async () => {
      const tickets = (await franchisee.get(
        `/api/v1/franchises/${franchiseId}/maintenance-tickets`,
      )) as { scooterCode: string }[];
      return tickets.map((ticket) => ticket.scooterCode);
    })
    .toContain(code);
}

async function openMapAs(page: Page, email: string) {
  const map = new MapPage(page);
  await map.withoutTiles();
  const login = new LoginPage(page);
  await login.goto();
  await login.signIn(email, demoPassword());
  await map.open();
  return map;
}

test(
  'the franchisee sees a possible theft, follows its route and marks the scooter recovered',
  story('SCRUM-100'),
  async ({ page, request }) => {
    const code = await scooterOnTheMap(request);
    const readings = await telemetry();
    try {
      await readings.reading(code, north(HUB, 300), 15);

      const map = await openMapAs(page, DEMO.franchisee.email);
      await expect(new AppShell(page).heading('Mapa da frota')).toBeVisible();
      await expect(map.alertOf(code)).toContainText('Possível roubo');
      await expect(map.scooter(code)).toContainText('possível roubo');

      await map.act(code, 'Ver percurso');
      await expect(map.routeOf(code)).toContainText('1 leituras');
      await readings.reading(code, north(HUB, 400), 18);
      // The route follows the scooter: the screen asks again every 5 s.
      await expect(map.routeOf(code)).toContainText('2 leituras', { timeout: 10_000 });

      await map.act(code, 'Recuperada');
      await expect(map.status).toHaveText(`${code} recuperada: está disponível outra vez`);
      await expect(map.alertOf(code)).toHaveCount(0);
      await expect(map.scooter(code)).toContainText('disponível', { timeout: 10_000 });
    } finally {
      await readings.close();
    }
  },
);

test(
  'a possibly stolen scooter with a fault goes to maintenance when it is recovered',
  links({ stories: ['SCRUM-100'], tasks: ['SCRUM-1174'] }),
  async ({ page, request }) => {
    const code = await scooterOnTheMap(request);
    const readings = await telemetry();
    try {
      await readings.reading(code, north(HUB, 300), 15);
      const map = await openMapAs(page, DEMO.franchisee.email);
      await expect(map.scooter(code)).toContainText('possível roubo');

      await readings.fault(code, 'BRAKE_WEAR');
      await untilTheTicketIsOpen(request, code);

      await map.act(code, 'Recuperada');
      await expect(map.status).toHaveText(
        `${code} recuperada: está em manutenção, com um ticket aberto`,
      );
      await expect(map.scooter(code)).toContainText('em manutenção', { timeout: 10_000 });
    } finally {
      await readings.close();
    }
  },
);

test(
  'the ticket of a scooter lost for good is closed and the scooter stays out of the fleet',
  links({ stories: ['SCRUM-101'], tasks: ['SCRUM-1187'] }),
  async ({ page, request }) => {
    const code = await scooterOnTheMap(request);
    const readings = await telemetry();
    try {
      await readings.reading(code, north(HUB, 300), 15);
      const map = await openMapAs(page, DEMO.franchisee.email);
      await expect(map.scooter(code)).toContainText('possível roubo');
      await readings.fault(code, 'BRAKE_WEAR');
      await untilTheTicketIsOpen(request, code);

      page.once('dialog', (dialog) => dialog.accept());
      await map.act(code, 'Perdida');
      await expect(map.status).toHaveText(`${code} dada como perdida: saiu da frota`);

      const maintenance = new MaintenancePage(page);
      await maintenance.open();
      await expect(maintenance.ticketOf(code)).toContainText('(retirada da frota)');
      await maintenance.close(code);
      await expect(maintenance.status).toHaveText(
        `Ticket fechado: a ${code} continua retirada da frota`,
      );
      await expect(maintenance.ticketOf(code)).toHaveCount(0);
    } finally {
      await readings.close();
    }
  },
);

test(
  'the franchisee sends a scooter that went too fast to maintenance',
  story('SCRUM-100'),
  async ({ page, request }) => {
    const code = await scooterOnTheMap(request);
    const readings = await telemetry();
    try {
      await readings.reading(code, HUB, 40);

      const map = await openMapAs(page, DEMO.franchisee.email);
      await expect(map.alertOf(code)).toContainText('Excesso de velocidade: 40 km/h');
      await expect(map.alertOf(code).getByRole('button', { name: 'Ver percurso' })).toHaveCount(0);

      await map.act(code, 'Abrir ticket');
      await expect(map.status).toHaveText(`Ticket de manutenção aberto para a ${code}`);
      await expect(map.scooter(code)).toContainText('em manutenção', { timeout: 10_000 });
    } finally {
      await readings.close();
    }
  },
);

test(
  'the manager sees the scooters of the residence on the map without acting on alerts',
  story('SCRUM-100'),
  async ({ page }) => {
    const map = await openMapAs(page, DEMO.manager.email);

    await expect(new AppShell(page).heading('Mapa da residência')).toBeVisible();
    await expect(map.mapAttribution).toBeVisible();
    await expect(map.scooter('TR-001')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Recuperada' })).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Dar como perdida' })).toHaveCount(0);
  },
);

test('the live map has no axe violations', story('SCRUM-100'), async ({ page }) => {
  const map = await openMapAs(page, DEMO.franchisee.email);
  await expect(map.scooter('TR-001')).toBeVisible();

  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa']).analyze();
  expect(results.violations).toEqual([]);
});
