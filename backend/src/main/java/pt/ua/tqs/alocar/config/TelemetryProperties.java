package pt.ua.tqs.alocar.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import pt.ua.tqs.alocar.domain.AlertPolicy;
import pt.ua.tqs.alocar.domain.TelemetryRetention;

/**
 * SCRUM-362: how long telemetry readings are kept. US12 (BR10): the speed limit and the hub radius of
 * the alerts. The values in application.properties are «proposta» and must be confirmed by the group.
 */
@ConfigurationProperties(prefix = "alocar.telemetry")
public record TelemetryProperties(Duration retention, double speedingThresholdKmh, double hubRadiusMeters) {

    public AlertPolicy toAlertPolicy() {
        return new AlertPolicy(speedingThresholdKmh, hubRadiusMeters);
    }

    public TelemetryRetention toRetention() {
        return new TelemetryRetention(retention);
    }
}
