package pt.ua.tqs.alocar.adapters.web;

import java.time.Instant;
import pt.ua.tqs.alocar.domain.TelemetryReading;

/** US12: one reading on the route of a scooter that may have been stolen. */
public record RoutePointResponse(double latitude, double longitude, Double speedKmh, Instant recordedAt) {

    static RoutePointResponse from(TelemetryReading reading) {
        return new RoutePointResponse(
                reading.getLatitude(), reading.getLongitude(), reading.getSpeedKmh(), reading.getRecordedAt());
    }
}
