package pt.ua.tqs.alocar.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import pt.ua.tqs.alocar.domain.TelemetryRetention;

/**
 * SCRUM-362: how long telemetry readings are kept. The value in application.properties is «proposta»
 * and must be confirmed by the group.
 */
@ConfigurationProperties(prefix = "alocar.telemetry")
public record TelemetryProperties(Duration retention) {

    public TelemetryRetention toRetention() {
        return new TelemetryRetention(retention);
    }
}
