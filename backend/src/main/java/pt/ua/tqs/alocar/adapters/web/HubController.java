package pt.ua.tqs.alocar.adapters.web;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.application.HubService;
import pt.ua.tqs.alocar.domain.Hub;

@RestController
@RequestMapping("/api/v1/hubs")
public class HubController {

    private final HubService hubService;

    public HubController(HubService hubService) {
        this.hubService = hubService;
    }

    @GetMapping
    public List<HubResponse> listHubs() {
        return hubService.listHubs().stream()
                .map(hub -> HubResponse.from(hub, hubService.countAvailableScooters(hub.getId())))
                .toList();
    }

    /**
     * US09: the residence manager sets the days the hub opens and, optionally, one window of hours in
     * blocks of 15 minutes (no hours: open all day). Invalid schedules give 400.
     */
    @PutMapping("/{hubId}/opening-hours")
    public HubResponse changeOpeningHours(@PathVariable Long hubId, @RequestBody OpeningHoursRequest request) {
        Hub hub = hubService.changeOpeningHours(
                hubId, request.openDays(), request.openingTime(), request.closingTime());
        return HubResponse.from(hub, hubService.countAvailableScooters(hub.getId()));
    }

    @GetMapping("/{hubId}/scooters")
    public List<ScooterResponse> listScooters(@PathVariable Long hubId) {
        return hubService.listScooters(hubId).stream().map(ScooterResponse::from).toList();
    }
}
