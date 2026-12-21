package pt.ua.tqs.alocar.application.port;

import java.time.Instant;
import java.util.Optional;

/** Port to the connection the fleet's telemetry arrives by. */
public interface FleetLink {

    /** Since when the backend receives the telemetry without interruption; empty while it does not. */
    Optional<Instant> connectedSince();
}
