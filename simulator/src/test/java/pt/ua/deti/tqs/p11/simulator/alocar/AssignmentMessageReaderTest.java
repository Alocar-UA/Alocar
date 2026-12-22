package pt.ua.deti.tqs.p11.simulator.alocar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pt.ua.deti.tqs.p11.simulator.telemetry.Position;
import tools.jackson.databind.json.JsonMapper;

/** Alocar: the messages in which the backend announces its scooters. */
class AssignmentMessageReaderTest {

  private static final String TOPIC = "fleet/alocar/vehicles/TR-007/assignment";

  private final AssignmentMessageReader reader =
      new AssignmentMessageReader(JsonMapper.builder().build());

  @Test
  void anAssignment_saysTheHubItsPositionAndWhetherTheScooterIsInUse() {
    String payload =
        """
        {"schemaVersion": "1.0.0", "messageId": "7d9f2c4e-3b1a-4e55-9a60-0c1f8f6b1a01",
         "type": "assignment", "timestamp": "2026-11-23T08:35:00Z", "fleetId": "alocar",
         "vehicleId": "TR-007",
         "data": {"hubId": "hub-12", "position": {"lat": 40.6310, "lon": -8.6590}, "inUse": true}}
        """;

    assertThat(reader.read(TOPIC, payload))
        .contains(new Assignment("TR-007", "hub-12", new Position(40.6310, -8.6590), true));
  }

  @Test
  void aHubThatIsNotOnTheMap_hasNoPosition() {
    assertThat(
            reader.read(
                TOPIC, "{\"data\": {\"hubId\": \"hub-12\", \"position\": null, \"inUse\": false}}"))
        .contains(new Assignment("TR-007", "hub-12", null, false));
  }

  @Test
  void anEmptyMessage_saysTheScooterLeftTheFleet() {
    assertThat(reader.read(TOPIC, "")).isEmpty();
    assertThat(reader.vehicleOf(TOPIC)).isEqualTo("TR-007");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "not json",
        "[]",
        "{}",
        "{\"data\": {\"position\": null, \"inUse\": false}}",
        "{\"data\": {\"hubId\": \"hub-12\", \"position\": null}}",
        "{\"data\": {\"hubId\": \"hub-12\", \"position\": {\"lat\": 40.6}, \"inUse\": false}}",
        "{\"data\": {\"hubId\": \"hub-12\", \"position\": {\"lat\": 95, \"lon\": 0}, \"inUse\": false}}",
        "{\"data\": {\"hubId\": \"hub/12\", \"position\": null, \"inUse\": false}}"
      })
  void anythingElse_isRefused(String payload) {
    assertThatThrownBy(() -> reader.read(TOPIC, payload))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void anotherTopic_isRefused() {
    assertThatThrownBy(() -> reader.vehicleOf("fleet/alocar/vehicles/TR-007/telemetry"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
