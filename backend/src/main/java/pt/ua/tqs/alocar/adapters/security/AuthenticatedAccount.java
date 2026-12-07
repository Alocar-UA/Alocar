package pt.ua.tqs.alocar.adapters.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import pt.ua.tqs.alocar.application.Caller;
import pt.ua.tqs.alocar.domain.Role;

/** BR12: reads who is calling from the claims of the validated JWT. */
public final class AuthenticatedAccount {

    private AuthenticatedAccount() {}

    public static Caller from(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new IllegalArgumentException("The request is not authenticated with a JWT");
        }
        return new Caller(
                Long.valueOf(jwt.getSubject()),
                Role.valueOf(jwt.getClaimAsString(TokenIssuer.ROLE)),
                longClaim(jwt, TokenIssuer.RESIDENT_ID),
                longClaim(jwt, TokenIssuer.SUBFLEET_ID),
                longClaim(jwt, TokenIssuer.FRANCHISE_ID));
    }

    private static Long longClaim(Jwt jwt, String name) {
        Object value = jwt.getClaim(name);
        return value instanceof Number number ? number.longValue() : null;
    }
}
