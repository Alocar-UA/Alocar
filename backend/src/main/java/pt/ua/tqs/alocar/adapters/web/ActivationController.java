package pt.ua.tqs.alocar.adapters.web;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.application.AccountService;

/** BR12: the invited franchisee or manager sets the first password with the activation link. */
@RestController
public class ActivationController {

    private final AccountService accountService;

    public ActivationController(AccountService accountService) {
        this.accountService = accountService;
    }

    /**
     * Public. Sets the password and consumes the link (204). An unknown, used or expired link gives
     * 410 «O link de ativação é inválido ou expirou»; a password the policy refuses gives 400 and
     * leaves the link valid.
     */
    @PostMapping("/api/v1/activations")
    @SecurityRequirements
    public ResponseEntity<Void> activate(@RequestBody ActivateRequest request) {
        accountService.activate(request.token(), request.password());
        return ResponseEntity.noContent().build();
    }
}
