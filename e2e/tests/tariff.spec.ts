import { expect, test } from '@playwright/test';
import { FranchisesPage } from '../pages/FranchisesPage';
import { LoginPage } from '../pages/LoginPage';
import { TariffPage } from '../pages/TariffPage';
import { DEMO } from '../support/accounts';
import { activateAndSignIn } from '../support/activation';
import { demoPassword } from '../support/env';
import { story } from '../support/story';
import { unique } from '../support/unique';

/**
 * US14 on a franchise of its own, registered by the franchisor for this test: the demo franchise
 * keeps the network tariff that the pick-up and return tests expect (they run in parallel).
 */
test(
  'the franchisee sets the tariff and the late fine of the franchise',
  story('SCRUM-102'),
  async ({ page, browser }) => {
    const id = unique();
    const holderEmail = `titular.tarifa.${id}@exemplo.pt`;
    const login = new LoginPage(page);
    await login.goto();
    await login.signIn(DEMO.franchisor.email, demoPassword());
    const franchises = new FranchisesPage(page);
    await franchises.register(`Cidade Tarifa ${id}`, holderEmail);
    const link = await franchises.activationLink.inputValue();

    await activateAndSignIn(browser, link, holderEmail, async (holderPage) => {
      const tariff = new TariffPage(holderPage);
      await tariff.open();
      // A new franchise starts with the network tariff.
      await expect(tariff.rate).toHaveValue('5');
      await expect(tariff.fine).toHaveValue('20');

      await tariff.define('10', '30');
      await expect(tariff.status).toHaveText(
        /^Tarifa guardada: 0,10\s€ por minuto; coima de 0,30\s€ por minuto de atraso\./,
      );

      await holderPage.reload();
      await expect(tariff.inForce).toHaveText(
        /^Em vigor: 0,10\s€ por minuto; coima de 0,30\s€ por minuto a partir de 10 min de atraso\.$/,
      );

      await tariff.define('-1', '30');
      await expect(tariff.alert).toHaveText(
        'Não foi possível guardar a tarifa: indique um número inteiro de cêntimos entre 0 e 10000 (100 €).',
      );
    });
  },
);
