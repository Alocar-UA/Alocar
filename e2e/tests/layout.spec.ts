import { expect, test, type Page } from '@playwright/test';
import { AppShell } from '../pages/AppShell';
import { CurrentUsePage } from '../pages/CurrentUsePage';
import { HistoryPage } from '../pages/HistoryPage';
import { LoginPage } from '../pages/LoginPage';
import { PickUpPage } from '../pages/PickUpPage';
import { ReportFaultPage } from '../pages/ReportFaultPage';
import { newResidentWithScooter } from '../support/resident';
import { task } from '../support/story';
import { rideAndLockAtItsHub } from '../support/telemetry';

/** A small phone: the resident uses Alocar on one. */
const PHONE = { width: 375, height: 740 };

/** The page is no wider than the screen, so nothing makes the resident scroll sideways. */
async function expectNoSidewaysScroll(page: Page) {
  await expect
    .poll(() => page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth))
    .toBeLessThanOrEqual(0);
}

test.describe('on a phone', () => {
  test.use({ viewport: PHONE });

  test(
    'the resident screens fit the width of the phone',
    task('SCRUM-1113'),
    async ({ page, request }) => {
      const resident = await newResidentWithScooter(request);
      const login = new LoginPage(page);
      await login.goto();
      await expect(page.getByRole('button', { name: 'Entrar' })).toBeVisible();
      await expectNoSidewaysScroll(page);

      await login.signIn(resident.email, resident.password);
      await expect(new AppShell(page).heading('Hubs')).toBeVisible();
      await expectNoSidewaysScroll(page);

      const pickUp = new PickUpPage(page);
      await pickUp.goto();
      await pickUp.chooseHub(resident.hubName);
      await pickUp.chooseScooter(resident.scooterCode);
      await expect(pickUp.total).toBeVisible();
      await expectNoSidewaysScroll(page);
      await pickUp.pay();
      await expect(pickUp.confirmation).toBeVisible();

      const currentUse = new CurrentUsePage(page);
      await currentUse.goto();
      await expect(currentUse.lockToFinish).toBeVisible();
      await expectNoSidewaysScroll(page);
      await rideAndLockAtItsHub(resident.scooterCode);
      // The screen asks again every 5 s.
      await expect(currentUse.confirmation).toBeVisible({ timeout: 10_000 });

      const fault = new ReportFaultPage(page);
      await fault.goto();
      await fault.chooseHub(resident.hubName);
      await expect(fault.scooter(resident.scooterCode)).toBeVisible();
      await expectNoSidewaysScroll(page);

      const history = new HistoryPage(page);
      await history.goto();
      await expect(history.rows(history.uses)).toHaveCount(1);
      await expect(history.rows(history.payments)).toHaveCount(1);
      await expectNoSidewaysScroll(page);
    },
  );
});
