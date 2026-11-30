package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** US14: the franchisee sets the rate per minute (BR4) and the fine per late minute (BR8) of the city. */
class FranchiseTariffTest {

    private static final Tariff NETWORK = new Tariff(5, 20, Duration.ofMinutes(10), 10, 480);

    private final Franchise valeDaRia = new Franchise("Vale da Ria");

    @Test
    @Requirement("SCRUM-102")
    void franchiseWithoutItsOwnRatesUsesTheNetworkTariff() {
        assertThat(valeDaRia.tariff(NETWORK)).isEqualTo(NETWORK);
    }

    /** Only the two rates change: the 10 minute threshold and the duration limits stay. */
    @Test
    @Requirement("SCRUM-102")
    void franchiseRatesReplaceOnlyTheRatesOfTheNetworkTariff() {
        valeDaRia.defineRates(7, 35);

        assertThat(valeDaRia.tariff(NETWORK)).isEqualTo(new Tariff(7, 35, Duration.ofMinutes(10), 10, 480));
    }

    @Test
    @Requirement("SCRUM-102")
    void negativeRatesAreRejectedAndChangeNothing() {
        valeDaRia.defineRates(7, 35);

        assertThatThrownBy(() -> valeDaRia.defineRates(-1, 35)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> valeDaRia.defineRates(7, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThat(valeDaRia.tariff(NETWORK).ratePerMinuteCents()).isEqualTo(7);
        assertThat(valeDaRia.tariff(NETWORK).finePerLateMinuteCents()).isEqualTo(35);
    }

    @Test
    @Requirement("SCRUM-102")
    void rateLimitsAreInclusive() {
        valeDaRia.defineRates(0, 0);
        assertThat(valeDaRia.tariff(NETWORK).ratePerMinuteCents()).isZero();
        assertThat(valeDaRia.tariff(NETWORK).finePerLateMinuteCents()).isZero();

        valeDaRia.defineRates(10_000, 10_000);
        assertThat(valeDaRia.tariff(NETWORK).ratePerMinuteCents()).isEqualTo(10_000);
        assertThat(valeDaRia.tariff(NETWORK).finePerLateMinuteCents()).isEqualTo(10_000);

        assertThatThrownBy(() -> valeDaRia.defineRates(10_001, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> valeDaRia.defineRates(0, 10_001)).isInstanceOf(IllegalArgumentException.class);
    }
}
