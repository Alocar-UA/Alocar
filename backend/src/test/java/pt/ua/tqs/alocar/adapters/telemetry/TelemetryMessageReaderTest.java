package pt.ua.tqs.alocar.adapters.telemetry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pt.ua.tqs.alocar.adapters.telemetry.TelemetryMessage.Reading;

/** SCRUM-362: what the reader checks beyond the contract examples: the topic, the fleet and the version. */
class TelemetryMessageReaderTest {

    private static final String TOPIC = "fleet/alocar/vehicles/TR-001/telemetry";

    private final TelemetryMessageReader reader = new TelemetryMessageReader("alocar");

    @Test
    @Requirement("SCRUM-362")
    void aNewerMinorVersionIsRead() {
        assertThat(reader.read(TOPIC, telemetry("1.3.0", "alocar", "TR-001"))).isInstanceOf(Reading.class);
    }

    @Test
    @Requirement("SCRUM-362")
    void aNewerMajorVersionIsRefused() {
        assertRefused(TOPIC, telemetry("2.0.0", "alocar", "TR-001"));
    }

    @Test
    @Requirement("SCRUM-362")
    void theVehicleOfTheTopicMustBeTheOneOfTheMessage() {
        assertRefused("fleet/alocar/vehicles/TR-002/telemetry", telemetry("1.0.0", "alocar", "TR-001"));
    }

    @Test
    @Requirement("SCRUM-362")
    void theFleetOfTheMessageMustBeTheOneOfTheTopic() {
        assertRefused(TOPIC, telemetry("1.0.0", "outra", "TR-001"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "fleet/outra/vehicles/TR-001/telemetry",
                "fleet/alocar/vehicles/TR-001/commands",
                "fleet/alocar/vehicles/TR-001",
                "fleet/alocar/vehicles/TR-001/telemetry/extra"
            })
    @Requirement("SCRUM-362")
    void topicsOfOtherFleetsOrKindsAreRefused(String topic) {
        assertRefused(topic, telemetry("1.0.0", topic.split("/")[1], "TR-001"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not json", "[]", "{\"schemaVersion\": \"1.0.0\"}"})
    @Requirement("SCRUM-362")
    void malformedPayloadsAreRefused(String payload) {
        assertRefused(TOPIC, payload.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @Requirement("SCRUM-362")
    void aNegativeSpeedIsRefused() {
        byte[] payload = new String(telemetry("1.0.0", "alocar", "TR-001"), StandardCharsets.UTF_8)
                .replace("\"speedKmh\": 12.5", "\"speedKmh\": -1")
                .getBytes(StandardCharsets.UTF_8);

        assertRefused(TOPIC, payload);
    }

    private void assertRefused(String topic, byte[] payload) {
        assertThatThrownBy(() -> reader.read(topic, payload)).isInstanceOf(InvalidTelemetryMessageException.class);
    }

    private static byte[] telemetry(String version, String fleet, String vehicle) {
        return """
                {"schemaVersion": "%s", "messageId": "7d9f2c4e-3b1a-4e55-9a60-0c1f8f6b1a01", "type": "telemetry",
                 "timestamp": "2026-11-23T08:35:00Z", "fleetId": "%s", "vehicleId": "%s",
                 "data": {"batteryPercent": 80, "lockState": "locked", "position": {"lat": 40.6405, "lon": -8.6538},
                          "hubId": "hub-01", "faultCode": null, "speedKmh": 12.5}}"""
                .formatted(version, fleet, vehicle)
                .getBytes(StandardCharsets.UTF_8);
    }
}
