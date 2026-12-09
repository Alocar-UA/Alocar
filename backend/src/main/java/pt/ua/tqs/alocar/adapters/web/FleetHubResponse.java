package pt.ua.tqs.alocar.adapters.web;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import pt.ua.tqs.alocar.domain.GeoPoint;
import pt.ua.tqs.alocar.domain.Hub;

/**
 * US11: a hub as the franchisee sees it, with its subfleet, capacity and the scooters there, and where it
 * is on the map (US12; null when it was not placed).
 */
public record FleetHubResponse(
        Long id,
        String name,
        String block,
        int capacity,
        Long subfleetId,
        String subfleetName,
        LocalTime openingTime,
        LocalTime closingTime,
        List<DayOfWeek> openDays,
        List<ScooterResponse> scooters,
        Double latitude,
        Double longitude) {

    static FleetHubResponse from(Hub hub, List<ScooterResponse> scooters) {
        return new FleetHubResponse(
                hub.getId(),
                hub.getName(),
                hub.getBlock(),
                hub.getCapacity(),
                hub.getSubfleet().getId(),
                hub.getSubfleet().getName(),
                hub.getOpeningTime(),
                hub.getClosingTime(),
                hub.getOpenDays().stream().sorted().toList(),
                scooters,
                hub.location().map(GeoPoint::latitude).orElse(null),
                hub.location().map(GeoPoint::longitude).orElse(null));
    }
}
