package pt.ua.deti.tqs.p11.simulator.alocar;

import com.hivemq.client.mqtt.mqtt5.Mqtt5AsyncClient;
import java.time.Duration;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import pt.ua.deti.tqs.p11.simulator.config.ScenarioConfig;
import pt.ua.deti.tqs.p11.simulator.engine.SimulationRunner;
import pt.ua.deti.tqs.p11.simulator.telemetry.TelemetryPublisher;
import tools.jackson.databind.json.JsonMapper;

/**
 * Alocar: with {@code simulator.fleet.follow}, the simulator reports the scooters the app announces
 * and not the ones of the scenario, which gives only the simulation parameters and the scripted
 * faults. Everything is wired here, so the classes imported from the teaching team do not change.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(FleetProperties.class)
@ConditionalOnBooleanProperty("simulator.fleet.follow")
public class AlocarFleetConfiguration {

  @Bean
  AssignedFleet assignedFleet(
      ScenarioConfig scenario,
      FleetProperties properties,
      @Qualifier("telemetryPublisher") TelemetryPublisher publisher) {
    return new AssignedFleet(
        scenario.fleetId(),
        scenario.simulation(),
        properties.ride(),
        properties.except(),
        publisher,
        new Random(scenario.simulation().seed()));
  }

  /** The one the engine gets: the scenario's vehicles are not published. */
  @Bean
  @Primary
  TelemetryPublisher scenarioTelemetryPublisher() {
    return telemetry -> CompletableFuture.completedFuture(null);
  }

  @Bean
  SimulationRunner assignedFleetRunner(
      AssignedFleet fleet, ScenarioConfig scenario, ScheduledExecutorService simulationScheduler) {
    return new SimulationRunner(
        fleet::tick,
        Duration.ofMillis(Math.round(scenario.simulation().emissionIntervalSeconds() * 1000)),
        simulationScheduler);
  }

  @Bean
  AssignmentSubscriber assignmentSubscriber(
      Mqtt5AsyncClient mqttClient,
      ScenarioConfig scenario,
      JsonMapper jsonMapper,
      AssignedFleet fleet,
      ScheduledExecutorService simulationScheduler) {
    AssignmentSubscriber subscriber =
        new AssignmentSubscriber(
            mqttClient,
            scenario.fleetId(),
            new AssignmentMessageReader(jsonMapper),
            fleet,
            simulationScheduler);
    subscriber.subscribe();
    return subscriber;
  }
}
