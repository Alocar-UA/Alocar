package pt.ua.tqs.alocar.adapters.web;

import java.time.Instant;
import pt.ua.tqs.alocar.application.ScooterOnMap;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterPosition;
import pt.ua.tqs.alocar.domain.ScooterStatus;

/**
 * US12 (BR9): a scooter on the live map with its state and hub, at its last reported position. The
 * position fields are null while the scooter has never reported.
 */
public record ScooterPositionResponse(
        Long scooterId,
        String scooterCode,
        ScooterStatus status,
        Long hubId,
        String hubName,
        Double latitude,
        Double longitude,
        Double speedKmh,
        Instant recordedAt) {

    static ScooterPositionResponse from(ScooterOnMap onMap) {
        Scooter scooter = onMap.scooter();
        ScooterPosition position = onMap.position();
        return new ScooterPositionResponse(
                scooter.getId(),
                scooter.getCode(),
                scooter.getStatus(),
                scooter.getHub().getId(),
                scooter.getHub().getName(),
                position == null ? null : position.getLatitude(),
                position == null ? null : position.getLongitude(),
                position == null ? null : position.getSpeedKmh(),
                position == null ? null : position.getRecordedAt());
    }
}
