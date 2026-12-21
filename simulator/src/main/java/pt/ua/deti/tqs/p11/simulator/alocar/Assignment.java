package pt.ua.deti.tqs.p11.simulator.alocar;

import pt.ua.deti.tqs.p11.simulator.telemetry.Position;

/**
 * What the Alocar backend announced about one of its scooters.
 *
 * @param hubPosition where the hub is, or {@code null} if it is not on the map
 * @param inUse whether a resident has the scooter
 */
public record Assignment(String vehicleId, String hubId, Position hubPosition, boolean inUse) {}
