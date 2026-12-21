package pt.ua.tqs.alocar.adapters.telemetry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pt.ua.tqs.alocar.adapters.telemetry.TelemetryMessage.FaultRaised;
import pt.ua.tqs.alocar.adapters.telemetry.TelemetryMessage.Ignored;
import pt.ua.tqs.alocar.adapters.telemetry.TelemetryMessage.Reading;

/**
 * SCRUM-362: the backend reads the examples of the simulator's MQTT contract 1.0.0
 * (src/test/resources/contract/1.0.0, copied from simulator/contract/examples). Each example is sent on
 * the topic its own fleet and vehicle give, as the simulator would publish it.
 */
class TelemetryContractTest {

    private final TelemetryMessageReader reader = new TelemetryMessageReader("fleet-01");

    @Test
    @Requirement("SCRUM-100")
    void aReadingLockedInAHubGivesThePositionTheSpeedTheTimeAndTheHub() {
        assertThat(read("valid/telemetry-in-hub.json"))
                .isEqualTo(new Reading("bike-0042", Instant.parse("2026-11-10T10:00:00Z"), 40.6405, -8.6538, 0.0, true, "hub-03"));
    }

    @Test
    @Requirement("SCRUM-100")
    void aReadingOnTheMoveGivesItsSpeed() {
        assertThat(read("valid/telemetry-moving-no-hub.json"))
                .isEqualTo(new Reading("bike-0042", Instant.parse("2026-11-10T10:07:30Z"), 40.6412, -8.6501, 17.2, false, null));
    }

    /** US04: it has no position to record, but its lock may end a use. */
    @Test
    @Requirement("SCRUM-92")
    void aReadingWithoutPositionStillGivesTheHubWhereTheScooterIsLocked() {
        assertThat(read("valid/telemetry-hub-only-with-fault.json"))
                .isEqualTo(new Reading("scooter-0007", Instant.parse("2026-11-10T10:12:00Z"), null, null, null, true, "hub-01"));
    }

    /** US04: the contract allows it, and it is not the same as unlocked. */
    @Test
    @Requirement("SCRUM-92")
    void aReadingLockedWithoutHubIsStillLocked() {
        String message = new String(load("valid/telemetry-in-hub.json")).replace("\"hub-03\"", "null");

        assertThat(reader.read("fleet/fleet-01/vehicles/bike-0042/telemetry", message.getBytes()))
                .isEqualTo(new Reading(
                        "bike-0042", Instant.parse("2026-11-10T10:00:00Z"), 40.6405, -8.6538, 0.0, true, null));
    }

    @Test
    @Requirement("SCRUM-101")
    void aRaisedFaultGivesItsCodeSeverityAndDescription() {
        assertThat(read("valid/event-fault-raised.json"))
                .isEqualTo(new FaultRaised(
                        "bike-0042",
                        Instant.parse("2026-11-10T10:05:12Z"),
                        "BRAKE_WEAR",
                        "WARNING",
                        "Rear brake pad below threshold"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "valid/event-fault-cleared.json",
                "valid/event-lock-changed.json",
                "valid/event-unknown-type-from-newer-minor.json"
            })
    void otherEventsAreValidButIgnored(String example) {
        // A cleared fault does not close the ticket: the technician does (BR11). Unknown event types of a
        // newer minor version must be ignored, as the contract asks.
        assertThat(read(example)).isInstanceOf(Ignored.class);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "invalid/telemetry-bad-schema-version.json",
                "invalid/telemetry-missing-schema-version.json",
                "invalid/telemetry-latitude-out-of-range.json",
                "invalid/telemetry-timestamp-not-utc.json",
                "invalid/telemetry-vehicle-id-with-slash.json",
                "invalid/telemetry-wrong-envelope-type.json",
                "invalid/event-fault-raised-without-fault-code.json",
                "invalid/event-unknown-severity.json"
            })
    void invalidMessagesAreRefused(String example) {
        assertThatThrownBy(() -> read(example)).isInstanceOf(InvalidTelemetryMessageException.class);
    }

    @Test
    @Requirement("SCRUM-100")
    void aReadingWithNeitherPositionNorHubHasNothingToRecord() {
        // Invalid for the contract (no position and no hub); the backend needs only the position.
        assertThat(read("invalid/telemetry-no-position-and-no-hub.json")).isInstanceOf(Ignored.class);
    }

    /** Sends the example on fleet/{fleetId}/vehicles/{vehicleId}/(telemetry|events). */
    private TelemetryMessage read(String example) {
        byte[] payload = load(example);
        String name = example.substring(example.indexOf('/') + 1);
        String kind = name.startsWith("telemetry-") ? "telemetry" : "events";
        String vehicle = new String(payload).replaceAll("(?s).*\"vehicleId\":\\s*\"([^\"]*)\".*", "$1");
        return reader.read("fleet/fleet-01/vehicles/" + vehicle + "/" + kind, payload);
    }

    private static byte[] load(String example) {
        try (InputStream in = TelemetryContractTest.class.getResourceAsStream("/contract/1.0.0/" + example)) {
            if (in == null) {
                throw new IllegalArgumentException("No example " + example);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
