package pt.ua.tqs.alocar.adapters.security;

import java.time.Clock;
import java.time.Instant;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;
import pt.ua.tqs.alocar.domain.Account;

/**
 * BR12: issues the HS256 JWT of an account. Claims: sub = account id, role, and the id of the role's
 * scope (residentId, subfleetId or franchiseId). No refresh: the user logs in again after it expires.
 */
@Component
public class TokenIssuer {

    static final String ROLE = "role";
    static final String RESIDENT_ID = "residentId";
    static final String SUBFLEET_ID = "subfleetId";
    static final String FRANCHISE_ID = "franchiseId";

    private final JwtEncoder encoder;
    private final Clock clock;
    private final SecurityProperties properties;

    public TokenIssuer(JwtEncoder encoder, Clock clock, SecurityProperties properties) {
        this.encoder = encoder;
        this.clock = clock;
        this.properties = properties;
    }

    public IssuedToken issue(Account account) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.tokenValidity());
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .subject(String.valueOf(account.getId()))
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim(ROLE, account.getRole().name());
        if (account.getResidentId() != null) {
            claims.claim(RESIDENT_ID, account.getResidentId());
        }
        if (account.getSubfleetId() != null) {
            claims.claim(SUBFLEET_ID, account.getSubfleetId());
        }
        if (account.getFranchiseId() != null) {
            claims.claim(FRANCHISE_ID, account.getFranchiseId());
        }
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
        return new IssuedToken(token, expiresAt);
    }
}
