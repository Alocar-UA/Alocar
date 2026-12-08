package pt.ua.tqs.alocar.adapters.web;

import java.time.Instant;
import pt.ua.tqs.alocar.domain.MaintenanceTicket;
import pt.ua.tqs.alocar.domain.ScooterStatus;

/**
 * US07: the ticket opened by a fault report. A report only succeeds after the scooter went to
 * maintenance, so its state is always MAINTENANCE here. US13 added the ticket's deadline.
 */
public record FaultReportResponse(
        long ticketId,
        long scooterId,
        ScooterStatus scooterStatus,
        String description,
        Instant reportedAt,
        Instant deadline) {

    static FaultReportResponse from(MaintenanceTicket ticket) {
        return new FaultReportResponse(
                ticket.getId(),
                ticket.getScooter().getId(),
                ScooterStatus.MAINTENANCE,
                ticket.getDescription(),
                ticket.getOpenedAt(),
                ticket.getDeadline());
    }
}
