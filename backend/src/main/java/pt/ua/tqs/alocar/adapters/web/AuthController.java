package pt.ua.tqs.alocar.adapters.web;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.adapters.security.AuthenticatedAccount;
import pt.ua.tqs.alocar.adapters.security.TokenIssuer;
import pt.ua.tqs.alocar.application.AuthService;
import pt.ua.tqs.alocar.domain.Account;

@RestController
public class AuthController {

    private final AuthService authService;
    private final TokenIssuer tokenIssuer;

    public AuthController(AuthService authService, TokenIssuer tokenIssuer) {
        this.authService = authService;
        this.tokenIssuer = tokenIssuer;
    }

    /**
     * BR12: log in with email and password and get a JWT valid for 8 hours. Unknown email, account
     * not yet activated and wrong password all give the same 401 «Email ou password inválidos».
     */
    @PostMapping("/api/v1/auth/login")
    @SecurityRequirements
    public LoginResponse login(@RequestBody LoginRequest request) {
        Account account = authService.login(request.email(), request.password());
        return LoginResponse.from(tokenIssuer.issue(account), account);
    }

    /** BR12: the account of the token, with the name of its scope. Without a valid token: 401. */
    @GetMapping("/api/v1/me")
    public MeResponse me(Authentication authentication) {
        Account account = authService.account(AuthenticatedAccount.from(authentication).accountId());
        return MeResponse.from(account, authService.scopeName(account));
    }
}
