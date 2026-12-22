package pt.ua.deti.tqs.p11.simulator.alocar;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import pt.ua.deti.tqs.p11.simulator.config.SimulationParams;
import pt.ua.deti.tqs.p11.simulator.engine.Trip;
import pt.ua.deti.tqs.p11.simulator.telemetry.LockState;
import pt.ua.deti.tqs.p11.simulator.telemetry.Position;
import pt.ua.deti.tqs.p11.simulator.telemetry.VehicleTelemetry;

/** Alocar: the scooters the app announced, parked at their hubs and ridden when they are in use. */
class AssignedFleetTest {

  private static final Position HUB = new Position(40.6310, -8.6590);

  /** A reading every 5 s at 15 km/h; the battery loses 1 % a minute riding and gains 2 % parked. */
  private static final SimulationParams PARAMS = new SimulationParams(5, 42, 0, 1, 2, 0, 15);

  private final List<VehicleTelemetry> published = new ArrayList<>();
  private final AssignedFleet fleet = fleetExcept(Set.of());

  @Test
  void anAssignedScooter_isReportedLockedAtItsHub() {
    fleet.assign(new Assignment("TR-007", "hub-12", HUB, false));

    VehicleTelemetry reading = tick();

    assertThat(reading.fleetId()).isEqualTo("alocar");
    assertThat(reading.vehicleId()).isEqualTo("TR-007");
    assertThat(reading.lockState()).isEqualTo(LockState.LOCKED);
    assertThat(reading.hubId()).contains("hub-12");
    assertThat(reading.position()).contains(HUB);
    assertThat(reading.speedKmh()).contains(0.0);
  }

  @Test
  void aScooterInUse_isUnlockedRidesAwayAndIsLockedBackAtItsHub() {
    fleet.assign(new Assignment("TR-007", "hub-12", HUB, false));
    tick();

    fleet.assign(new Assignment("TR-007", "hub-12", HUB, true));
    List<VehicleTelemetry> ride = new ArrayList<>();
    for (int i = 0; i < 12; i++) {
      ride.add(tick());
    }
    VehicleTelemetry back = tick();

    // 60 s of ride, one reading every 5 s: out for 30 s at 15 km/h (125 m) and back.
    assertThat(ride)
        .allSatisfy(reading -> {
          assertThat(reading.lockState()).isEqualTo(LockState.UNLOCKED);
          assertThat(reading.hubId()).isEmpty();
          assertThat(reading.speedKmh()).contains(15.0);
        });
    assertThat(metersAway(ride.get(0))).isZero();
    assertThat(metersAway(ride.get(6))).isBetween(124.0, 126.0);
    assertThat(metersAway(ride.get(11))).isBetween(20.0, 22.0);
    assertThat(back.lockState()).isEqualTo(LockState.LOCKED);
    assertThat(back.hubId()).contains("hub-12");
    assertThat(back.position()).contains(HUB);
  }

  /** The app takes a moment to announce that the use ended, or never does if it is down. */
  @Test
  void aScooterThatCameBack_staysLockedUntilItIsPickedUpAgain() {
    fleet.assign(new Assignment("TR-007", "hub-12", HUB, true));
    ticks(12);

    fleet.assign(new Assignment("TR-007", "hub-12", HUB, true));
    assertThat(ticks(3)).allMatch(reading -> reading.lockState() == LockState.LOCKED);

    fleet.assign(new Assignment("TR-007", "hub-12", HUB, false));
    fleet.assign(new Assignment("TR-007", "hub-12", HUB, true));
    assertThat(tick().lockState()).isEqualTo(LockState.UNLOCKED);
  }

  @Test
  void aUseTheAppEnded_bringsTheScooterBackToItsHub() {
    fleet.assign(new Assignment("TR-007", "hub-12", HUB, true));
    ticks(4);

    fleet.assign(new Assignment("TR-007", "hub-12", HUB, false));

    assertThat(tick().position()).contains(HUB);
  }

  /** Without coordinates there is nowhere to draw the ride, but the lock still tells the story. */
  @Test
  void aHubWithoutPosition_reportsOnlyTheLockAndTheHub() {
    fleet.assign(new Assignment("TR-007", "hub-12", null, true));

    List<VehicleTelemetry> ride = ticks(12);
    VehicleTelemetry back = tick();

    assertThat(ride)
        .allSatisfy(reading -> {
          assertThat(reading.lockState()).isEqualTo(LockState.UNLOCKED);
          assertThat(reading.position()).isEmpty();
          assertThat(reading.hubId()).contains("hub-12");
          assertThat(reading.speedKmh()).contains(0.0);
        });
    assertThat(back.lockState()).isEqualTo(LockState.LOCKED);
    assertThat(back.position()).isEmpty();
  }

  @Test
  void aTransferredScooter_isReportedAtItsNewHub() {
    Position other = new Position(40.6318, -8.6578);
    fleet.assign(new Assignment("TR-007", "hub-12", HUB, false));
    fleet.assign(new Assignment("TR-007", "hub-13", other, false));

    VehicleTelemetry reading = tick();

    assertThat(reading.hubId()).contains("hub-13");
    assertThat(reading.position()).contains(other);
  }

  @Test
  void aRemovedScooter_isNotReportedAnyMore() {
    fleet.assign(new Assignment("TR-007", "hub-12", HUB, false));
    fleet.remove("TR-007");
    fleet.remove("TR-008");

    fleet.tick();

    assertThat(published).isEmpty();
  }

  /** Another simulator reports them (TR-006 in the speeding demo). */
  @Test
  void anExceptedScooter_isNeverReported() {
    AssignedFleet withoutTr006 = fleetExcept(Set.of("TR-006"));
    withoutTr006.assign(new Assignment("TR-006", "hub-12", HUB, false));

    withoutTr006.tick();

    assertThat(published).isEmpty();
  }

  @Test
  void theBattery_drainsWhileRidingAndChargesWhileParked() {
    fleet.assign(new Assignment("TR-007", "hub-12", HUB, true));

    assertThat(tick().batteryPercent()).isEqualTo(100);
    ticks(11);
    double afterTheRide = tick().batteryPercent();
    assertThat(afterTheRide).isBetween(98.9, 99.1);
    assertThat(tick().batteryPercent()).isGreaterThan(afterTheRide);
  }

  private AssignedFleet fleetExcept(Set<String> except) {
    return new AssignedFleet(
        "alocar",
        PARAMS,
        Duration.ofSeconds(60),
        except,
        telemetry -> {
          published.add(telemetry);
          return CompletableFuture.completedFuture(null);
        },
        new Random(42));
  }

  private VehicleTelemetry tick() {
    published.clear();
    fleet.tick();
    assertThat(published).hasSize(1);
    return published.get(0);
  }

  private List<VehicleTelemetry> ticks(int count) {
    List<VehicleTelemetry> readings = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      readings.add(tick());
    }
    return readings;
  }

  private static double metersAway(VehicleTelemetry reading) {
    return Trip.distanceKm(HUB, reading.position().orElseThrow()) * 1000;
  }
}
