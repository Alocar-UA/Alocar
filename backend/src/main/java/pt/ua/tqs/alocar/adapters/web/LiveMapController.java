package pt.ua.tqs.alocar.adapters.web;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.application.LiveMapService;

/**
 * US12 (BR9): the live map, polled by the screen every 5 s. BR12: the franchisee sees the whole
 * franchise, the manager of a residence only its scooters, the franchisor reads any franchise. Only the
 * franchisee sees the route of a scooter that may have been stolen (RGPD).
 */
@RestController
public class LiveMapController {

    private final LiveMapService liveMap;

    public LiveMapController(LiveMapService liveMap) {
        this.liveMap = liveMap;
    }

    /** Every scooter of the franchise at its last position (null fields: it never reported). 404 if unknown. */
    @GetMapping("/api/v1/franchises/{franchiseId}/scooter-positions")
    @PreAuthorize("@scope.readFranchise(authentication, #franchiseId)")
    public List<ScooterPositionResponse> ofFranchise(@PathVariable Long franchiseId) {
        return liveMap.ofFranchise(franchiseId).stream().map(ScooterPositionResponse::from).toList();
    }

    /** Every scooter of one residence (subfleet) at its last position. 404 if unknown. */
    @GetMapping("/api/v1/subfleets/{subfleetId}/scooter-positions")
    @PreAuthorize("@scope.readSubfleet(authentication, #subfleetId)")
    public List<ScooterPositionResponse> ofSubfleet(@PathVariable Long subfleetId) {
        return liveMap.ofSubfleet(subfleetId).stream().map(ScooterPositionResponse::from).toList();
    }

    /**
     * The route of the scooter of a THEFT alert, from its opening until it closed (or now), the oldest
     * reading first. 409 ALERT_WRONG_KIND for a speeding alert.
     */
    @GetMapping("/api/v1/alerts/{alertId}/route")
    @PreAuthorize("@scope.alert(authentication, #alertId)")
    public List<RoutePointResponse> route(@PathVariable Long alertId) {
        return liveMap.route(alertId).stream().map(RoutePointResponse::from).toList();
    }
}
