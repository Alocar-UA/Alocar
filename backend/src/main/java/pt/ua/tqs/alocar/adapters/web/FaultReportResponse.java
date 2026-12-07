package pt.ua.tqs.alocar.adapters.web;

import java.time.Instant;
import pt.ua.tqs.alocar.application.port.MaintenanceTicket;
import pt.ua.tqs.alocar.domain.ScooterStatus;

/**
 * US07: the ticket opened by a fault report. A report only succeeds after the scooter went to
 * maintenance, so its state is always MAINTENANCE here.
 */
public record FaultReportResponse(
        long ticketId, long scooterId, ScooterStatus scooterStatus, String description, Instant reportedAt) {

    static FaultReportResponse from(MaintenanceTicket ticket) {
        return new FaultReportResponse(
                ticket.id(), ticket.scooterId(), ScooterStatus.MAINTENANCE, ticket.description(), ticket.openedAt());
    }
}
