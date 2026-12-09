package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.adapters.security.AuthenticatedAccount;
import pt.ua.tqs.alocar.application.FleetService;
import pt.ua.tqs.alocar.domain.Hub;

/** US11 (UC8): the franchisee registers hubs and scooters and transfers scooters within the city. */
@RestController
public class FleetController {

    private final FleetService fleetService;

    public FleetController(FleetService fleetService) {
        this.fleetService = fleetService;
    }

    /** The franchises in the caller's scope, by city: all for the franchisor, their own for a franchisee. */
    @GetMapping("/api/v1/franchises")
    @PreAuthorize("hasAnyRole('FRANCHISEE', 'FRANCHISOR')")
    public List<FranchiseResponse> franchises(Authentication authentication) {
        return fleetService.franchises(AuthenticatedAccount.from(authentication)).stream()
                .map(FranchiseResponse::from)
                .toList();
    }

    /** Every hub of the franchise (all its subfleets), by name, with its scooters. */
    @GetMapping("/api/v1/franchises/{franchiseId}/hubs")
    @PreAuthorize("@scope.readFranchise(authentication, #franchiseId)")
    public List<FleetHubResponse> hubsOfFranchise(@PathVariable Long franchiseId) {
        return withScooters(fleetService.hubsOfFranchise(franchiseId));
    }

    /** The hubs of the subfleet, by name, with their scooters. */
    @GetMapping("/api/v1/subfleets/{subfleetId}/hubs")
    @PreAuthorize("@scope.readSubfleet(authentication, #subfleetId)")
    public List<FleetHubResponse> hubsOfSubfleet(@PathVariable Long subfleetId) {
        return withScooters(fleetService.hubsOfSubfleet(subfleetId));
    }

    /** Registers a hub in the subfleet; it starts always open. 409 HUB_NAME_TAKEN if the city has it. */
    @PostMapping("/api/v1/subfleets/{subfleetId}/hubs")
    @PreAuthorize("@scope.manageSubfleet(authentication, #subfleetId)")
    public ResponseEntity<FleetHubResponse> registerHub(
            @PathVariable Long subfleetId, @Valid @RequestBody RegisterHubRequest request) {
        Hub hub = fleetService.registerHub(
                subfleetId, request.name(), request.block(), request.capacity(), request.location());
        return ResponseEntity.status(HttpStatus.CREATED).body(FleetHubResponse.from(hub, List.of()));
    }

    /** Adds an available scooter with a generated code. 409 HUB_FULL when the hub has no room. */
    @PostMapping("/api/v1/hubs/{hubId}/scooters")
    @PreAuthorize("@scope.manageHub(authentication, #hubId)")
    public ResponseEntity<ScooterResponse> registerScooter(@PathVariable Long hubId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ScooterResponse.from(fleetService.registerScooter(hubId)));
    }

    /**
     * Moves an available scooter to a hub of the same franchise. 409 with HUB_FULL,
     * SCOOTER_NOT_AVAILABLE or SAME_HUB. BR12: the scooter and the target hub must both be in the
     * franchisee's franchise (403 otherwise), so BR1 (409) is only reached when the scope allows it.
     */
    @PostMapping("/api/v1/scooters/{scooterId}/transfers")
    @PreAuthorize("@scope.transfer(authentication, #scooterId, #request.hubId())")
    public ResponseEntity<ScooterTransferResponse> transfer(
            @PathVariable Long scooterId, @Valid @RequestBody TransferScooterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ScooterTransferResponse.from(fleetService.transfer(scooterId, request.hubId())));
    }

    /** The scooter's transfers, most recent first. */
    @GetMapping("/api/v1/scooters/{scooterId}/transfers")
    @PreAuthorize("@scope.readScooter(authentication, #scooterId)")
    public List<ScooterTransferResponse> transfers(@PathVariable Long scooterId) {
        return fleetService.transfers(scooterId).stream()
                .map(ScooterTransferResponse::from)
                .toList();
    }

    private List<FleetHubResponse> withScooters(List<Hub> hubs) {
        Map<Long, List<ScooterResponse>> scootersByHub =
                fleetService.scootersAt(hubs.stream().map(Hub::getId).toList()).stream()
                        .map(ScooterResponse::from)
                        .collect(Collectors.groupingBy(ScooterResponse::hubId));
        return hubs.stream()
                .map(hub -> FleetHubResponse.from(hub, scootersByHub.getOrDefault(hub.getId(), List.of())))
                .toList();
    }
}
