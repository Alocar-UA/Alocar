package pt.ua.deti.tqs.p11.simulator.alocar;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;
import pt.ua.deti.tqs.p11.simulator.config.SimulationParams;
import pt.ua.deti.tqs.p11.simulator.engine.BatteryModel;
import pt.ua.deti.tqs.p11.simulator.engine.BatteryModel.Activity;
import pt.ua.deti.tqs.p11.simulator.engine.Trip;
import pt.ua.deti.tqs.p11.simulator.telemetry.LockState;
import pt.ua.deti.tqs.p11.simulator.telemetry.Position;
import pt.ua.deti.tqs.p11.simulator.telemetry.TelemetryPublisher;
import pt.ua.deti.tqs.p11.simulator.telemetry.VehicleTelemetry;

/**
 * The scooters the Alocar backend announced, instead of the ones of a scenario. Each one is locked
 * at its hub until a resident picks it up; then it plays the resident: it is unlocked, rides out
 * and back for a set time and is locked at the same hub again, as Alocar requires (BR7). The trips
 * of the {@code SimulationEngine} always end at another hub, so they cannot do this.
 *
 * <p>Not thread-safe, like the engine: everything runs on the simulation thread.
 */
public class AssignedFleet {

  private static final double KM_PER_DEGREE = 111.195;
  private static final double SECONDS_PER_HOUR = 3600;

  private final String fleetId;
  private final double intervalSeconds;
  private final double rideSpeedKmh;
  private final double rideSeconds;
  private final BatteryModel batteryModel;
  private final Set<String> except;
  private final TelemetryPublisher publisher;
  private final RandomGenerator random;
  private final Map<String, Scooter> scooters = new LinkedHashMap<>();

  /**
   * @param ride how long a scooter is out when a resident picks it up
   * @param except scooters left to another simulator
   */
  public AssignedFleet(
      String fleetId,
      SimulationParams params,
      Duration ride,
      Set<String> except,
      TelemetryPublisher publisher,
      RandomGenerator random) {
    this.fleetId = fleetId;
    this.intervalSeconds = params.emissionIntervalSeconds();
    this.rideSpeedKmh = params.rideSpeedKmh();
    this.rideSeconds = ride.toMillis() / 1000.0;
    this.batteryModel =
        new BatteryModel(params.drainPercentPerMinute(), params.chargePercentPerMinute());
    this.except = Set.copyOf(except);
    this.publisher = publisher;
    this.random = random;
  }

  /** Adds the scooter, moves it to another hub, or starts or ends its ride, as the app says. */
  public void assign(Assignment assignment) {
    if (except.contains(assignment.vehicleId())) {
      return;
    }
    Scooter scooter = scooters.computeIfAbsent(assignment.vehicleId(), id -> new Scooter(id));
    scooter.hubId = assignment.hubId();
    scooter.hubPosition = assignment.hubPosition();
    // One ride for each pick-up: the same announcement may come again (MQTT QoS 1).
    if (assignment.inUse() && !scooter.inUse) {
      scooter.riding = true;
      scooter.rideElapsedSeconds = 0;
      scooter.wayOut = wayOutFrom(assignment.hubPosition());
    } else if (!assignment.inUse()) {
      scooter.riding = false;
    }
    scooter.inUse = assignment.inUse();
  }

  /** The scooter left the app's fleet. */
  public void remove(String vehicleId) {
    scooters.remove(vehicleId);
  }

  /** Publishes one reading per scooter, then moves each one an interval forward. */
  public void tick() {
    for (Scooter scooter : scooters.values()) {
      publisher.publish(telemetryOf(scooter));
      advance(scooter);
    }
  }

  private VehicleTelemetry telemetryOf(Scooter scooter) {
    boolean onTheRoad = scooter.riding && scooter.wayOut != null;
    return new VehicleTelemetry(
        fleetId,
        scooter.id,
        scooter.batteryPercent,
        scooter.riding ? LockState.UNLOCKED : LockState.LOCKED,
        onTheRoad ? positionOf(scooter) : scooter.hubPosition,
        onTheRoad ? null : scooter.hubId,
        null,
        onTheRoad ? rideSpeedKmh : 0.0);
  }

  /** Out for half of the ride and back by the same way. */
  private Position positionOf(Scooter scooter) {
    double elapsed = scooter.rideElapsedSeconds;
    return scooter.wayOut.positionAt(Math.min(elapsed, rideSeconds - elapsed));
  }

  private void advance(Scooter scooter) {
    Activity activity = scooter.riding ? Activity.RIDING : Activity.PARKED_AT_HUB;
    scooter.batteryPercent = batteryModel.next(scooter.batteryPercent, activity, intervalSeconds);
    if (scooter.riding) {
      scooter.rideElapsedSeconds += intervalSeconds;
      scooter.riding = scooter.rideElapsedSeconds < rideSeconds;
    }
  }

  /**
   * In a random direction, as far as half of the ride allows; {@code null} without a hub position.
   */
  private Trip wayOutFrom(Position hub) {
    if (hub == null) {
      return null;
    }
    double halfRideSeconds = rideSeconds / 2;
    double degrees = rideSpeedKmh * halfRideSeconds / SECONDS_PER_HOUR / KM_PER_DEGREE;
    double bearing = random.nextDouble() * 2 * Math.PI;
    Position turningPoint =
        new Position(
            hub.lat() + degrees * Math.cos(bearing),
            hub.lon() + degrees * Math.sin(bearing) / Math.cos(Math.toRadians(hub.lat())));
    return new Trip(hub, turningPoint, halfRideSeconds);
  }

  /** State of one scooter. */
  private static final class Scooter {
    private final String id;
    private String hubId;
    private Position hubPosition;
    private double batteryPercent = 100;
    private boolean inUse;
    private boolean riding;
    private double rideElapsedSeconds;

    /** From the hub to where the ride turns back; {@code null} if the hub is not on the map. */
    private Trip wayOut;

    private Scooter(String id) {
      this.id = id;
    }
  }
}
