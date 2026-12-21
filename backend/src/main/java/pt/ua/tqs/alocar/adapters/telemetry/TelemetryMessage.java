package pt.ua.tqs.alocar.adapters.telemetry;

import java.time.Instant;

/** SCRUM-362: what a message of the telemetry contract 1.x means for the backend. */
public sealed interface TelemetryMessage {

    /**
     * A telemetry message with a position: where the vehicle was, how fast, and when; {@code docked} when it
     * was locked at a hub (US04).
     */
    record Reading(
            String vehicleId, Instant recordedAt, double latitude, double longitude, Double speedKmh, boolean docked)
            implements TelemetryMessage {}

    /** An event FAULT_RAISED: the vehicle detected a fault. */
    record FaultRaised(String vehicleId, Instant detectedAt, String faultCode, String severity, String description)
            implements TelemetryMessage {}

    /** A valid message the backend has nothing to do with (no position, other event types). */
    record Ignored(String reason) implements TelemetryMessage {}
}
