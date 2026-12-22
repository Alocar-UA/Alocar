package pt.ua.deti.tqs.p11.simulator.alocar;

import com.hivemq.client.mqtt.datatypes.MqttQos;
import com.hivemq.client.mqtt.mqtt5.Mqtt5AsyncClient;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Adapter: listens to what the Alocar backend announces about its scooters. The messages are
 * retained, so subscribing gives the whole fleet, whichever of the two started first.
 */
public class AssignmentSubscriber {

  private static final Logger LOG = LoggerFactory.getLogger(AssignmentSubscriber.class);

  private final Mqtt5AsyncClient client;
  private final String fleetId;
  private final AssignmentMessageReader reader;
  private final AssignedFleet fleet;
  private final Executor simulationThread;

  /**
   * @param simulationThread the executor that also runs {@link AssignedFleet#tick()}
   */
  public AssignmentSubscriber(
      Mqtt5AsyncClient client,
      String fleetId,
      AssignmentMessageReader reader,
      AssignedFleet fleet,
      Executor simulationThread) {
    this.client = client;
    this.fleetId = fleetId;
    this.reader = reader;
    this.fleet = fleet;
    this.simulationThread = simulationThread;
  }

  /** Subscribes in the background; the client subscribes again by itself when it reconnects. */
  public void subscribe() {
    String filter = "fleet/" + fleetId + "/vehicles/+/assignment";
    client
        .subscribeWith()
        .topicFilter(filter)
        .qos(MqttQos.AT_LEAST_ONCE)
        .callback(message -> onMessage(message.getTopic().toString(), message.getPayloadAsBytes()))
        .send()
        .whenComplete((ack, error) -> {
          if (error == null) {
            LOG.info("Following the scooters announced on {}", filter);
          } else {
            LOG.error("Could not subscribe to {}: {}", filter, error.getMessage());
          }
        });
  }

  /** Never throws: an exception in the MQTT client's callback could stop the subscription. */
  void onMessage(String topic, byte[] payload) {
    try {
      String vehicleId = reader.vehicleOf(topic);
      Optional<Assignment> assignment =
          reader.read(topic, new String(payload, StandardCharsets.UTF_8));
      simulationThread.execute(
          () -> assignment.ifPresentOrElse(fleet::assign, () -> fleet.remove(vehicleId)));
    } catch (IllegalArgumentException e) {
      LOG.warn("Ignored a message on {}: {}", topic, e.getMessage());
    }
  }
}
