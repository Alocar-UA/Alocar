package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.Valid;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.application.UseService;
import pt.ua.tqs.alocar.domain.Use;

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

    /** US03: pick up a free scooter for a chosen duration, paid up front. */
    @PostMapping("/api/v1/uses")
    public ResponseEntity<UseResponse> start(@Valid @RequestBody StartUseRequest request) {
        UseResponse use = toResponse(
                useService.start(request.residentId(), request.scooterId(), request.durationMinutes()));
        return ResponseEntity.created(URI.create("/api/v1/uses/" + use.id())).body(use);
    }

    @GetMapping("/api/v1/uses/{useId}")
    public UseResponse get(@PathVariable Long useId) {
        return toResponse(useService.get(useId));
    }

    /** US04: return the scooter at the pick-up hub and see the fine, if any. */
    @PostMapping("/api/v1/uses/{useId}/return")
    public UseResponse returnScooter(@PathVariable Long useId, @Valid @RequestBody ReturnScooterRequest request) {
        return toResponse(useService.returnScooter(useId, request.hubId()));
    }

    /** US06: the resident's current and previous uses, most recent first. */
    @GetMapping("/api/v1/residents/{residentId}/uses")
    public List<UseResponse> history(@PathVariable Long residentId) {
        return useService.history(residentId).stream().map(this::toResponse).toList();
    }

    /** US06: the resident's payments (durations and fines), most recent first. */
    @GetMapping("/api/v1/residents/{residentId}/payments")
    public List<PaymentResponse> payments(@PathVariable Long residentId) {
        return useService.payments(residentId).stream().map(PaymentResponse::from).toList();
    }

    private UseResponse toResponse(Use use) {
        return UseResponse.from(use, clock.instant(), returnWarningBefore);
    }
}
