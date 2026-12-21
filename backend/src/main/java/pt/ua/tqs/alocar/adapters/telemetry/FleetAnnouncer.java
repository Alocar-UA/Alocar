package pt.ua.tqs.alocar.adapters.telemetry;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;
import pt.ua.tqs.alocar.application.FleetService;
import pt.ua.tqs.alocar.domain.GeoPoint;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * SCRUM-362: tells the fleet simulator which scooters the network has, at which hub, and which are in use, so it
 * also simulates the ones added in the app (US11) and rides them when a resident picks them up (US03, US04).
 *
 * <p>One retained message per scooter on fleet/{fleetId}/vehicles/{code}/assignment, so a simulator that starts
 * later gets the whole fleet; an empty one removes the scooter. It is an Alocar addition to the telemetry contract
 * (simulator/README.md): real scooters would ignore it.
 *
 * <p>It compares the fleet with what it last said and sends the differences, instead of being called by each use
 * case: no change can be forgotten, a failure is retried by itself, and no request waits for the broker.
 */
public class FleetAnnouncer {

    /** The connection to the broker, as this class needs it. */
    interface Broker {

        /** Since when it is connected; empty while it is not. */
        Optional<Instant> connectedSince();

        /** Publishes the message and leaves it on the broker; returns whether it was sent. */
        boolean publishRetained(String topic, byte[] payload);
    }

    /** What the simulator needs to know of a scooter; all null when it left the fleet. */
    private record Assignment(String hubId, GeoPoint position, boolean inUse) {}

    private static final Assignment GONE = new Assignment(null, null, false);

    private final FleetService fleet;
    private final Broker broker;
    private final String fleetId;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder().build();
    private final Map<String, Assignment> announced = new HashMap<>();
    private Instant connection;

    FleetAnnouncer(FleetService fleet, Broker broker, String fleetId, Clock clock) {
        this.fleet = fleet;
        this.broker = broker;
        this.fleetId = fleetId;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${alocar.telemetry.mqtt.announce-every}")
    public void announce() {
        Instant connectedSince = broker.connectedSince().orElse(null);
        if (connectedSince == null) {
            return;
        }
        if (!connectedSince.equals(connection)) {
            // The broker keeps nothing across a restart, so a new connection starts over.
            announced.clear();
            connection = connectedSince;
        }
        for (Scooter scooter : fleet.wholeFleet()) {
            Assignment now = assignmentOf(scooter);
            if (!now.equals(announced.get(scooter.getCode())) && broker.publishRetained(topic(scooter), message(scooter, now))) {
                announced.put(scooter.getCode(), now);
            }
        }
    }

    private static Assignment assignmentOf(Scooter scooter) {
        if (scooter.getStatus() == ScooterStatus.RETIRED) {
            return GONE;
        }
        Hub hub = scooter.getHub();
        return new Assignment(
                "hub-" + hub.getId(), hub.location().orElse(null), scooter.getStatus() == ScooterStatus.IN_USE);
    }

    private String topic(Scooter scooter) {
        return "fleet/" + fleetId + "/vehicles/" + scooter.getCode() + "/assignment";
    }

    private byte[] message(Scooter scooter, Assignment assignment) {
        if (assignment.equals(GONE)) {
            return new byte[0];
        }
        ObjectNode message = json.createObjectNode()
                .put("schemaVersion", "1.0.0")
                .put("messageId", UUID.randomUUID().toString())
                .put("type", "assignment")
                .put("timestamp", clock.instant().toString())
                .put("fleetId", fleetId)
                .put("vehicleId", scooter.getCode());
        ObjectNode data = message.putObject("data").put("hubId", assignment.hubId());
        if (assignment.position() == null) {
            data.putNull("position");
        } else {
            data.putObject("position")
                    .put("lat", assignment.position().latitude())
                    .put("lon", assignment.position().longitude());
        }
        data.put("inUse", assignment.inUse());
        return json.writeValueAsString(message).getBytes(StandardCharsets.UTF_8);
    }
}
