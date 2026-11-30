package pt.ua.tqs.alocar.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import pt.ua.tqs.alocar.domain.Tariff;

/**
 * Network tariff: the rates of the franchises that have not set their own (US14), and the limits of
 * all of them. Values in application.properties are «proposta» and must be confirmed by the group.
 */
@ConfigurationProperties(prefix = "alocar.pricing")
public record PricingProperties(
        long ratePerMinuteCents,
        long finePerLateMinuteCents,
        Duration fineThreshold,
        int minDurationMinutes,
        int maxDurationMinutes) {

    public Tariff toTariff() {
        return new Tariff(
                ratePerMinuteCents, finePerLateMinuteCents, fineThreshold, minDurationMinutes, maxDurationMinutes);
    }
}
