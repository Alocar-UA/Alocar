package pt.ua.deti.tqs.p11.simulator.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * The Alocar scenarios (added by the Alocar project to this copy of the simulator) load without
 * problems and keep what the platform relies on: fleet "alocar", one reading every 5 s (Alocar rule
 * BR9) and vehicle ids equal to the scooter codes in the Alocar database.
 */
class AlocarScenariosTest {

  private static final double SCOOTER_SPEED_LIMIT_KMH = 25.0;

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner().withUserConfiguration(ScenarioConfiguration.class);

  private void withScenario(String file, Consumer<ScenarioConfig> check) {
    runner
        .withPropertyValues("simulator.scenario.file=classpath:scenarios/" + file)
        .run(context -> {
          assertThat(context).hasNotFailed();
          check.accept(context.getBean(ScenarioConfig.class));
        });
  }

  private static List<String> vehicleIds(ScenarioConfig config) {
    return config.vehicles().stream().map(VehicleConfig::id).toList();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"alocar.yml", "alocar-faults.yml", "alocar-speeding.yml", "alocar-load.yml"})
  void everyAlocarScenario_usesTheAlocarFleetAndAReadingEvery5Seconds(String file) {
    withScenario(
        file,
        config -> {
          assertThat(config.fleetId()).isEqualTo("alocar");
          assertThat(config.simulation().emissionIntervalSeconds()).isEqualTo(5.0);
        });
  }

  @Test
  void alocar_hasTheSeededScootersParkedWithoutTripsOrFaults() {
    withScenario(
        "alocar.yml",
        config -> {
          assertThat(vehicleIds(config))
              .containsExactly("TR-001", "TR-002", "TR-003", "TR-004", "TR-005");
          assertThat(config.simulation().tripProbability()).isZero();
          assertThat(config.simulation().faultProbability()).isZero();
          assertThat(config.faults()).isEmpty();
        });
  }

  @Test
  void alocarFaults_scriptsOneFaultOnTr004() {
    withScenario(
        "alocar-faults.yml",
        config -> {
          assertThat(config.faults()).hasSize(1);
          assertThat(config.faults().getFirst().vehicleId()).isEqualTo("TR-004");
          assertThat(config.faults().getFirst().faultCode()).isEqualTo("BRAKE_WEAR");
        });
  }

  @Test
  void alocarSpeeding_hasOnlyTr006RidingAboveTheScooterSpeedLimit() {
    withScenario(
        "alocar-speeding.yml",
        config -> {
          assertThat(vehicleIds(config)).containsExactly("TR-006");
          assertThat(config.simulation().tripProbability()).isEqualTo(1.0);
          assertThat(config.simulation().rideSpeedKmh()).isGreaterThan(SCOOTER_SPEED_LIMIT_KMH);
        });
  }

  @Test
  void alocarSpeeding_doesNotOverlapTheVehiclesOfTheMainScenario() {
    withScenario(
        "alocar.yml",
        main ->
            withScenario(
                "alocar-speeding.yml",
                demo ->
                    assertThat(vehicleIds(main)).doesNotContainAnyElementsOf(vehicleIds(demo))));
  }

  @Test
  void alocarLoad_has200GeneratedScooters() {
    withScenario(
        "alocar-load.yml",
        config -> {
          assertThat(config.vehicles()).hasSize(200);
          assertThat(vehicleIds(config)).startsWith("LOAD-0001").endsWith("LOAD-0200");
        });
  }
}
