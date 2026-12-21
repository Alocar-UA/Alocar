package pt.ua.tqs.alocar.adapters.web;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.application.OverdueUseService;
import pt.ua.tqs.alocar.application.UseService;

/**
 * US12 (decided with Pedro): scooters residents did not return. Listed with the alerts from
 * alocar.pricing.lost-after late; the franchisee declares one lost (late fine until then plus the loss
 * fine) and, if it comes back intact in time, waives the loss fine. BR12: the manager of the residence
 * and the franchisor only read the lists.
 */
@RestController
public class OverdueUseController {

    private final OverdueUseService overdueUses;
    private final UseService useService;

    public OverdueUseController(OverdueUseService overdueUses, UseService useService) {
        this.overdueUses = overdueUses;
        this.useService = useService;
    }

    @GetMapping("/api/v1/franchises/{franchiseId}/overdue-uses")
    @PreAuthorize("@scope.readFranchise(authentication, #franchiseId)")
    public List<OverdueUseResponse> ofFranchise(@PathVariable Long franchiseId) {
        return overdueUses.ofFranchise(franchiseId).stream().map(OverdueUseResponse::from).toList();
    }

    @GetMapping("/api/v1/subfleets/{subfleetId}/overdue-uses")
    @PreAuthorize("@scope.readSubfleet(authentication, #subfleetId)")
    public List<OverdueUseResponse> ofSubfleet(@PathVariable Long subfleetId) {
        return overdueUses.ofSubfleet(subfleetId).stream().map(OverdueUseResponse::from).toList();
    }

    /** The scooter is declared lost: the use ends and the fines are charged. 409 USE_NOT_LOST_YET, USE_ENDED. */
    @PostMapping("/api/v1/uses/{useId}/loss")
    @PreAuthorize("@scope.manageUse(authentication, #useId)")
    public OverdueUseResponse loss(@PathVariable Long useId) {
        useService.declareLost(useId);
        return OverdueUseResponse.from(overdueUses.lost(useId));
    }

    /**
     * The lost scooter came back intact: the loss fine is refunded (or, if the resident still owed it, the
     * debt is cancelled). If its hub has a place, the scooter is available again, or in maintenance if it has
     * an open ticket (BR11); otherwise it stays retired (scooterStatus, lossFineWaived) until lost-scooter-return. 409 NO_LOSS_FINE, LOSS_WAIVER_EXPIRED,
     * REFUND_DECLINED.
     */
    @PostMapping("/api/v1/uses/{useId}/loss-waiver")
    @PreAuthorize("@scope.manageUse(authentication, #useId)")
    public OverdueUseResponse lossWaiver(@PathVariable Long useId) {
        useService.waiveLossFine(useId);
        return OverdueUseResponse.from(overdueUses.lost(useId));
    }

    /**
     * SCRUM-1019: the loss fine was waived but the hub had no place, so the scooter waited, retired; it is
     * put back (available, or in maintenance if it has an open ticket) now that the hub has one. 409 HUB_FULL, SCOOTER_NOT_WAITING.
     */
    @PostMapping("/api/v1/uses/{useId}/lost-scooter-return")
    @PreAuthorize("@scope.manageUse(authentication, #useId)")
    public OverdueUseResponse lostScooterReturn(@PathVariable Long useId) {
        useService.returnLostScooter(useId);
        return OverdueUseResponse.from(overdueUses.lost(useId));
    }
}
