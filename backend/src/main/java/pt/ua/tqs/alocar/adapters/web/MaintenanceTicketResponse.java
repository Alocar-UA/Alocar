package pt.ua.tqs.alocar.adapters.web;

import java.time.Instant;
import pt.ua.tqs.alocar.domain.MaintenanceTicket;
import pt.ua.tqs.alocar.domain.ScooterStatus;

/** US13: a maintenance ticket, with its scooter and hub. closedAt is null while it is open. */
public record MaintenanceTicketResponse(
        Long id,
        Long scooterId,
        String scooterCode,
        ScooterStatus scooterStatus,
        Long hubId,
        String hubName,
        String description,
        Instant openedAt,
        Instant deadline,
        Instant closedAt) {

    static MaintenanceTicketResponse from(MaintenanceTicket ticket) {
        return new MaintenanceTicketResponse(
                ticket.getId(),
                ticket.getScooter().getId(),
                ticket.getScooter().getCode(),
                ticket.getScooter().getStatus(),
                ticket.getScooter().getHub().getId(),
                ticket.getScooter().getHub().getName(),
                ticket.getDescription(),
                ticket.getOpenedAt(),
                ticket.getDeadline(),
                ticket.getClosedAt());
    }
}
