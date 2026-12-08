package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.application.AccountService;

/**
 * US16 (minimal) and BR12: the franchisor registers franchises and invites their holder; the
 * franchisee invites the manager of a subfleet of the franchise. Each answer carries the activation
 * token, valid for 24 hours; inviting again replaces it, and an account already active gives 409.
 */
@RestController
public class AccountInvitationController {

    private final AccountService accountService;

    public AccountInvitationController(AccountService accountService) {
        this.accountService = accountService;
    }

    /** FRANCHISOR. A repeated city (CITY_TAKEN) or an email already in use (EMAIL_TAKEN) gives 409. */
    @PostMapping("/api/v1/franchises")
    @PreAuthorize("@scope.isFranchisor(authentication)")
    public ResponseEntity<RegisteredFranchiseResponse> registerFranchise(
            @Valid @RequestBody RegisterFranchiseRequest request) {
        RegisteredFranchiseResponse registered = RegisteredFranchiseResponse.from(
                accountService.registerFranchise(request.city(), request.holderEmail()));
        return ResponseEntity.created(URI.create("/api/v1/franchises/" + registered.franchiseId()))
                .body(registered);
    }

    /** FRANCHISOR. Invites the holder of a franchise without an active one, or sends a new link. */
    @PostMapping("/api/v1/franchises/{franchiseId}/holder")
    @PreAuthorize("@scope.isFranchisor(authentication)")
    public ResponseEntity<InvitationResponse> inviteHolder(
            @PathVariable Long franchiseId, @Valid @RequestBody InviteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(InvitationResponse.from(accountService.inviteFranchisee(franchiseId, request.email())));
    }

    /** FRANCHISEE of the subfleet's franchise. Invites its manager, or sends a new link. */
    @PostMapping("/api/v1/subfleets/{subfleetId}/manager")
    @PreAuthorize("@scope.manageSubfleet(authentication, #subfleetId)")
    public ResponseEntity<InvitationResponse> inviteManager(
            @PathVariable Long subfleetId, @Valid @RequestBody InviteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(InvitationResponse.from(accountService.inviteManager(subfleetId, request.email())));
    }
}
