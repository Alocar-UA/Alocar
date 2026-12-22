package pt.ua.deti.tqs.p11.simulator.alocar;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import pt.ua.deti.tqs.p11.simulator.config.SimulationParams;
import tools.jackson.databind.json.JsonMapper;

/** Alocar: each announcement changes the simulated fleet; a wrong one changes nothing. */
class AssignmentSubscriberTest {

  private static final String TOPIC = "fleet/alocar/vehicles/TR-007/assignment";
  private static final String PARKED =
      "{\"data\": {\"hubId\": \"hub-12\", \"position\": null, \"inUse\": false}}";

  private final List<String> reported = new ArrayList<>();
  private final AssignedFleet fleet =
      new AssignedFleet(
          "alocar",
          new SimulationParams(5, 42, 0),
          Duration.ofSeconds(60),
          Set.of(),
          telemetry -> {
            reported.add(telemetry.vehicleId());
            return CompletableFuture.completedFuture(null);
          },
          new Random(42));
  private final AssignmentSubscriber subscriber =
      new AssignmentSubscriber(
          null,
          "alocar",
          new AssignmentMessageReader(JsonMapper.builder().build()),
          fleet,
          Runnable::run);

  @Test
  void anAnnouncedScooter_joinsTheFleetUntilAnEmptyMessageRemovesIt() {
    message(PARKED);
    fleet.tick();
    assertThat(reported).containsExactly("TR-007");

    message("");
    fleet.tick();
    assertThat(reported).containsExactly("TR-007");
  }

  @Test
  void aWrongMessage_isIgnored() {
    message(PARKED);

    message("not json");
    subscriber.onMessage("fleet/alocar/vehicles/TR-007/telemetry", new byte[0]);

    fleet.tick();
    assertThat(reported).containsExactly("TR-007");
  }

  private void message(String payload) {
    subscriber.onMessage(TOPIC, payload.getBytes(StandardCharsets.UTF_8));
  }
}
