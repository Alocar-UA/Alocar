package pt.ua.tqs.alocar.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import pt.ua.tqs.alocar.domain.LateReturnPolicy;
import pt.ua.tqs.alocar.domain.Tariff;

/**
 * Network tariff: the rates of the franchises that have not set their own (US14), and the limits of
 * all of them. The BR8 cap and the US12 values were decided by the PO on 13/12/2026; the rates and
 * their limits were not asked and stay «proposta».
 */
@ConfigurationProperties(prefix = "alocar.pricing")
public record PricingProperties(
        long ratePerMinuteCents,
        long finePerLateMinuteCents,
        Duration fineThreshold,
        int minDurationMinutes,
        int maxDurationMinutes,
        long maxLateFineCents,
        Duration lostAfter,
        long lossFineCents,
        Duration lossWaiverWindow) {

    /** US12: the late fine cap, when a scooter may be declared lost and the loss fine's waiver. */
    public LateReturnPolicy toLateReturnPolicy() {
        return new LateReturnPolicy(maxLateFineCents, lostAfter, lossFineCents, lossWaiverWindow);
    }

    public Tariff toTariff() {
        return new Tariff(
                ratePerMinuteCents, finePerLateMinuteCents, fineThreshold, minDurationMinutes, maxDurationMinutes);
    }
}
