package pt.ua.tqs.alocar.adapters.web;

import java.time.Instant;
import pt.ua.tqs.alocar.domain.AlertKind;
import pt.ua.tqs.alocar.domain.AlertStatus;
import pt.ua.tqs.alocar.domain.ScooterAlert;
import pt.ua.tqs.alocar.domain.ScooterStatus;

/**
 * US12 (BR10): an alert raised by the telemetry, where the scooter was when it opened and what became
 * of it. closedAt is null while it is open; ticketId is set when it sent the scooter to maintenance.
 */
public record AlertResponse(
        Long id,
        AlertKind kind,
        AlertStatus status,
        Long scooterId,
        String scooterCode,
        ScooterStatus scooterStatus,
        Long hubId,
        String hubName,
        Instant openedAt,
        double latitude,
        double longitude,
        Double speedKmh,
        Instant closedAt,
        Long ticketId) {

    static AlertResponse from(ScooterAlert alert) {
        return new AlertResponse(
                alert.getId(),
                alert.getKind(),
                alert.getStatus(),
                alert.getScooter().getId(),
                alert.getScooter().getCode(),
                alert.getScooter().getStatus(),
                alert.getScooter().getHub().getId(),
                alert.getScooter().getHub().getName(),
                alert.getOpenedAt(),
                alert.getPosition().latitude(),
                alert.getPosition().longitude(),
                alert.getSpeedKmh(),
                alert.getClosedAt(),
                alert.getTicket() == null ? null : alert.getTicket().getId());
    }
}
