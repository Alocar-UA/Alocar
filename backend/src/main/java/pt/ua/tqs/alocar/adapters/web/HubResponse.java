package pt.ua.tqs.alocar.adapters.web;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import pt.ua.tqs.alocar.domain.GeoPoint;
import pt.ua.tqs.alocar.domain.Hub;

/**
 * A hub with the days it opens, its opening hours (null when open all day) and how many scooters are
 * free (US02), and where it is on the map (US12; null when it was not placed).
 */
public record HubResponse(
        Long id,
        String name,
        String block,
        int capacity,
        LocalTime openingTime,
        LocalTime closingTime,
        List<DayOfWeek> openDays,
        long availableScooters,
        Double latitude,
        Double longitude) {

    static HubResponse from(Hub hub, long availableScooters) {
        return new HubResponse(
                hub.getId(),
                hub.getName(),
                hub.getBlock(),
                hub.getCapacity(),
                hub.getOpeningTime(),
                hub.getClosingTime(),
                hub.getOpenDays().stream().sorted().toList(),
                availableScooters,
                hub.location().map(GeoPoint::latitude).orElse(null),
                hub.location().map(GeoPoint::longitude).orElse(null));
    }
}
