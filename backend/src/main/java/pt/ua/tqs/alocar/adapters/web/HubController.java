package pt.ua.tqs.alocar.adapters.web;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.adapters.security.AuthenticatedAccount;
import pt.ua.tqs.alocar.application.HubService;
import pt.ua.tqs.alocar.application.TariffService;
import pt.ua.tqs.alocar.domain.Hub;

@RestController
@RequestMapping("/api/v1/hubs")
public class HubController {

    private final HubService hubService;
    private final TariffService tariffService;

    public HubController(HubService hubService, TariffService tariffService) {
        this.hubService = hubService;
        this.tariffService = tariffService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public List<HubResponse> listHubs(Authentication authentication) {
        return hubService.listHubs(AuthenticatedAccount.from(authentication)).stream()
                .map(hub -> HubResponse.from(hub, hubService.countAvailableScooters(hub.getId())))
                .toList();
    }

    /**
     * US09: the residence manager sets the days the hub opens and, optionally, one window of hours in
     * blocks of 15 minutes (no hours: open all day). Invalid schedules give 400.
     */
    @PutMapping("/{hubId}/opening-hours")
    @PreAuthorize("@scope.hub(authentication, #hubId)")
    public HubResponse changeOpeningHours(@PathVariable Long hubId, @RequestBody OpeningHoursRequest request) {
        Hub hub = hubService.changeOpeningHours(
                hubId, request.openDays(), request.openingTime(), request.closingTime());
        return HubResponse.from(hub, hubService.countAvailableScooters(hub.getId()));
    }

    @GetMapping("/{hubId}/scooters")
    @PreAuthorize("@scope.readHub(authentication, #hubId)")
    public List<ScooterResponse> listScooters(@PathVariable Long hubId) {
        return hubService.listScooters(hubId).stream().map(ScooterResponse::from).toList();
    }

    /**
     * US03: the tariff of the uses that start now at the hub (price per minute, late fine and duration
     * limits), for the resident to see before paying. Unknown hub or hub without franchise: 404.
     */
    @GetMapping("/{hubId}/tariff")
    @PreAuthorize("@scope.readHub(authentication, #hubId)")
    public HubTariffResponse tariff(@PathVariable Long hubId) {
        return HubTariffResponse.from(hubId, tariffService.forHub(hubId));
    }
}
