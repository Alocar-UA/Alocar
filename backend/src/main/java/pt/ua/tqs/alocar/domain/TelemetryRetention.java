package pt.ua.tqs.alocar.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * SCRUM-362: how long telemetry readings are kept. They say where residents rode, so they are deleted
 * once they are no longer needed for the route of a stolen scooter (US12); the value was decided by
 * the PO on 13/12/2026.
 */
public record TelemetryRetention(Duration keepFor) {

    public TelemetryRetention {
        Objects.requireNonNull(keepFor, "keepFor");
        if (keepFor.isZero() || keepFor.isNegative()) {
            throw new IllegalArgumentException("The telemetry retention must be positive: " + keepFor);
        }
    }

    /** Readings recorded before this instant are deleted. */
    public Instant cutoff(Instant now) {
        return now.minus(keepFor);
    }
}
