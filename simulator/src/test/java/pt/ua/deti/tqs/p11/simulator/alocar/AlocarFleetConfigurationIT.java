package pt.ua.deti.tqs.p11.simulator.alocar;

import static org.assertj.core.api.Assertions.assertThat;

import com.hivemq.client.mqtt.datatypes.MqttQos;
import com.hivemq.client.mqtt.mqtt5.Mqtt5AsyncClient;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import pt.ua.deti.tqs.p11.simulator.SimulatorApplication;
import pt.ua.deti.tqs.p11.simulator.mqtt.MqttClientFactory;
import pt.ua.deti.tqs.p11.simulator.mqtt.MqttProperties;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Alocar: the whole simulator following the app's fleet, through a real Mosquitto broker. */
class AlocarFleetConfigurationIT {
  private static final int MQTT_PORT = 1883;
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Test
  void followingTheApp_itReportsTheAnnouncedScootersAndNotTheOnesOfTheScenario() throws Exception {
    try (GenericContainer<?> broker =
        new GenericContainer<>(DockerImageName.parse("eclipse-mosquitto:2.0.22"))
            .withCommand("mosquitto", "-c", "/mosquitto-no-auth.conf")
            .withExposedPorts(MQTT_PORT)
            .waitingFor(Wait.forListeningPort())) {
      broker.start();
      int port = broker.getMappedPort(MQTT_PORT);
      Mqtt5AsyncClient app =
          MqttClientFactory.create(new MqttProperties(broker.getHost(), port, "", "", "app"));
      app.connect().get(10, TimeUnit.SECONDS);
      BlockingQueue<JsonNode> readings = new LinkedBlockingQueue<>();
      app.subscribeWith()
          .topicFilter("fleet/alocar/vehicles/+/telemetry")
          .callback(message -> readings.add(JSON.readTree(message.getPayloadAsBytes())))
          .send()
          .get(10, TimeUnit.SECONDS);
      // Retained, and sent before the simulator starts: it still gets it.
      announce(app, "{\"hubId\": \"hub-12\", \"position\": null, \"inUse\": false}");

      try (ConfigurableApplicationContext simulator =
          new SpringApplicationBuilder(SimulatorApplication.class)
              .run(
                  "--simulator.mqtt.host=" + broker.getHost(),
                  "--simulator.mqtt.port=" + port,
                  "--simulator.scenario.file=classpath:scenarios/alocar.yml",
                  "--simulator.fleet.follow=true")) {
        JsonNode parked = readings.poll(15, TimeUnit.SECONDS);
        assertThat(parked).isNotNull();
        assertThat(parked.get("vehicleId").asString()).isEqualTo("TR-007");
        assertThat(parked.get("data").get("lockState").asString()).isEqualTo("locked");

        announce(app, "{\"hubId\": \"hub-12\", \"position\": null, \"inUse\": true}");

        JsonNode next = readings.poll(15, TimeUnit.SECONDS);
        assertThat(next).isNotNull();
        assertThat(next.get("vehicleId").asString()).isEqualTo("TR-007");
        assertThat(next.get("data").get("lockState").asString()).isEqualTo("unlocked");
      }
      app.disconnect().get(10, TimeUnit.SECONDS);
    }
  }

  private static void announce(Mqtt5AsyncClient app, String data) throws Exception {
    app.publishWith()
        .topic("fleet/alocar/vehicles/TR-007/assignment")
        .qos(MqttQos.AT_LEAST_ONCE)
        .retain(true)
        .payload(("{\"data\": " + data + "}").getBytes(StandardCharsets.UTF_8))
        .send()
        .get(10, TimeUnit.SECONDS);
  }
}
