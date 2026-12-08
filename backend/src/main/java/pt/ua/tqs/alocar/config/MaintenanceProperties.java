package pt.ua.tqs.alocar.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import pt.ua.tqs.alocar.domain.MaintenancePolicy;

/**
 * US13: the deadline of every maintenance ticket, counted from its opening. The value in
 * application.properties is «proposta» and must be confirmed by the group.
 */
@ConfigurationProperties(prefix = "alocar.maintenance")
public record MaintenanceProperties(Duration ticketDeadline) {

    public MaintenancePolicy toPolicy() {
        return new MaintenancePolicy(ticketDeadline);
    }
}
