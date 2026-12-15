package pt.ua.tqs.alocar.domain;

import java.time.Duration;
import java.time.Instant;

/**
 * US13 (UC9): how long the technician has to repair a scooter once its maintenance ticket is open.
 *
 * @param ticketDeadline time from opening a ticket to its deadline (48 h, decided by the PO on 13/12/2026)
 */
public record MaintenancePolicy(Duration ticketDeadline) {

    public MaintenancePolicy {
        if (ticketDeadline == null || ticketDeadline.isNegative() || ticketDeadline.isZero()) {
            throw new IllegalArgumentException("The ticket deadline must be after its opening");
        }
    }

    public Instant deadlineFor(Instant openedAt) {
        return openedAt.plus(ticketDeadline);
    }
}
