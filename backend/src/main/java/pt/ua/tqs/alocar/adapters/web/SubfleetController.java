package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.adapters.security.AuthenticatedAccount;
import pt.ua.tqs.alocar.application.SubfleetService;
import pt.ua.tqs.alocar.domain.Role;

/** US10 (UC8): the franchisee creates the subfleet of each client residence and manages its join link. */
@RestController
public class SubfleetController {

    private final SubfleetService subfleetService;

    public SubfleetController(SubfleetService subfleetService) {
        this.subfleetService = subfleetService;
    }

    /**
     * Creates the subfleet of a client residence in the franchise; it starts with an active join
     * link, whose token is only returned here and when the link is replaced.
     */
    @PostMapping("/api/v1/franchises/{franchiseId}/subfleets")
    @PreAuthorize("@scope.franchise(authentication, #franchiseId)")
    public ResponseEntity<CreatedSubfleetResponse> create(
            @PathVariable Long franchiseId, @Valid @RequestBody CreateSubfleetRequest request) {
        CreatedSubfleetResponse subfleet =
                CreatedSubfleetResponse.from(subfleetService.create(franchiseId, request.name()));
        return ResponseEntity.created(URI.create("/api/v1/subfleets/" + subfleet.id())).body(subfleet);
    }

    /** The subfleets of the franchise, by name. */
    @GetMapping("/api/v1/franchises/{franchiseId}/subfleets")
    @PreAuthorize("@scope.readFranchise(authentication, #franchiseId)")
    public List<SubfleetResponse> list(@PathVariable Long franchiseId) {
        return subfleetService.list(franchiseId).stream().map(SubfleetResponse::from).toList();
    }

    /**
     * The subfleet. Its manager and its franchisee also get the token of the active join link, to
     * share it with the residents (US08); the franchisor only reads, so does not get it.
     */
    @GetMapping("/api/v1/subfleets/{subfleetId}")
    @PreAuthorize("@scope.readSubfleet(authentication, #subfleetId)")
    public SubfleetResponse get(@PathVariable Long subfleetId, Authentication authentication) {
        Role role = AuthenticatedAccount.from(authentication).role();
        boolean sharesTheLink = role == Role.MANAGER || role == Role.FRANCHISEE;
        return sharesTheLink
                ? SubfleetResponse.withJoinToken(subfleetService.get(subfleetId))
                : SubfleetResponse.from(subfleetService.get(subfleetId));
    }

    /**
     * Replaces the join link with a new, active one; the previous link stops working. The link has no
     * URL of its own, so the answer is 200 with the new token and no Location.
     */
    @PostMapping("/api/v1/subfleets/{subfleetId}/join-link")
    @PreAuthorize("@scope.manageSubfleet(authentication, #subfleetId)")
    public JoinLinkResponse generateJoinLink(@PathVariable Long subfleetId) {
        return JoinLinkResponse.from(subfleetService.generateJoinLink(subfleetId));
    }

    /** Refuses new accounts through the join link; residents who already joined keep their account. */
    @DeleteMapping("/api/v1/subfleets/{subfleetId}/join-link")
    @PreAuthorize("@scope.manageSubfleet(authentication, #subfleetId)")
    public ResponseEntity<Void> disableJoinLink(@PathVariable Long subfleetId) {
        subfleetService.disableJoinLink(subfleetId);
        return ResponseEntity.noContent().build();
    }
}
