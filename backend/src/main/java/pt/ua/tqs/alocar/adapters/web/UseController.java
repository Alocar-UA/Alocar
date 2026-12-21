package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.Valid;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.adapters.security.AuthenticatedAccount;
import pt.ua.tqs.alocar.application.UseService;
import pt.ua.tqs.alocar.domain.Use;

/**
 * US03, US04, US06. BR12: only a resident starts or returns a use, always their own; uses and
 * payments are read by their resident and by the franchisee of the resident's franchise.
 */
@RestController
public class UseController {

    private final UseService useService;
    private final Clock clock;
    private final Duration returnWarningBefore;

    /** US05: {@code returnWarningBefore} is how long before the expected end the resident is warned. */
    public UseController(
            UseService useService,
            Clock clock,
            @Value("${alocar.uses.return-warning-before}") Duration returnWarningBefore) {
        this.useService = useService;
        this.clock = clock;
        this.returnWarningBefore = returnWarningBefore;
    }

    /** US03: pick up a free scooter for a chosen duration, paid up front; the resident is the token's. */
    @PostMapping("/api/v1/uses")
    @PreAuthorize("hasRole('RESIDENT') and @scope.isResident(authentication)")
    public ResponseEntity<UseResponse> start(@Valid @RequestBody StartUseRequest request, Authentication auth) {
        Long residentId = AuthenticatedAccount.from(auth).residentId();
        UseResponse use = toResponse(useService.start(residentId, request.scooterId(), request.durationMinutes()));
        return ResponseEntity.created(URI.create("/api/v1/uses/" + use.id())).body(use);
    }

    @GetMapping("/api/v1/uses/{useId}")
    @PreAuthorize("@scope.readUse(authentication, #useId)")
    public UseResponse get(@PathVariable Long useId) {
        return toResponse(useService.get(useId));
    }

    /**
     * US04: return the scooter at the pick-up hub and see the fine, if any. Locking the scooter at the hub
     * already ends the use; this is for a scooter that cannot say so (no signal, or a hub without location).
     * Refused with BR7 while the scooter reports it is not locked there.
     */
    @PostMapping("/api/v1/uses/{useId}/return")
    @PreAuthorize("@scope.ownUse(authentication, #useId)")
    public UseResponse returnScooter(@PathVariable Long useId, @Valid @RequestBody ReturnScooterRequest request) {
        return toResponse(useService.returnScooter(useId, request.hubId()));
    }

    /** US06: the resident's current and previous uses, most recent first. */
    @GetMapping("/api/v1/residents/{residentId}/uses")
    @PreAuthorize("@scope.resident(authentication, #residentId)")
    public List<UseResponse> history(@PathVariable Long residentId) {
        return useService.history(residentId).stream().map(this::toResponse).toList();
    }

    /** US06: the resident's payments (durations and fines), most recent first. */
    @GetMapping("/api/v1/residents/{residentId}/payments")
    @PreAuthorize("@scope.resident(authentication, #residentId)")
    public List<PaymentResponse> payments(@PathVariable Long residentId) {
        return useService.payments(residentId).stream().map(PaymentResponse::from).toList();
    }

    private UseResponse toResponse(Use use) {
        return UseResponse.from(use, clock.instant(), returnWarningBefore);
    }
}
