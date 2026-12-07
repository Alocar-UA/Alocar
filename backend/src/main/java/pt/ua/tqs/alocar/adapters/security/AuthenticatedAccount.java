package pt.ua.tqs.alocar.adapters.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import pt.ua.tqs.alocar.domain.Role;

/** BR12: who is calling, read from the claims of the validated JWT. */
public record AuthenticatedAccount(Long accountId, Role role, Long residentId, Long subfleetId, Long franchiseId) {

    public static AuthenticatedAccount from(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new IllegalArgumentException("The request is not authenticated with a JWT");
        }
        return new AuthenticatedAccount(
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
