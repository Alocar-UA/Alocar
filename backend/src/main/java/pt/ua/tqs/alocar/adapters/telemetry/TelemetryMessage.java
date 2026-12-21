package pt.ua.tqs.alocar.adapters.telemetry;

import java.time.Instant;

/** SCRUM-362: what a message of the telemetry contract 1.x means for the backend. */
public sealed interface TelemetryMessage {

    /**
     * A telemetry message: where the vehicle was, how fast, and when. The position is null when the vehicle
     * does not know it (both or neither); {@code dockedAt} is the hub where it was locked, by the id the fleet
     * gives to it, or null (US04).
     */
    record Reading(
            String vehicleId, Instant recordedAt, Double latitude, Double longitude, Double speedKmh, String dockedAt)
            implements TelemetryMessage {}

    /** An event FAULT_RAISED: the vehicle detected a fault. */
    record FaultRaised(String vehicleId, Instant detectedAt, String faultCode, String severity, String description)
            implements TelemetryMessage {}

    /** A valid message the backend has nothing to do with (neither position nor hub, other event types). */
    record Ignored(String reason) implements TelemetryMessage {}
}
