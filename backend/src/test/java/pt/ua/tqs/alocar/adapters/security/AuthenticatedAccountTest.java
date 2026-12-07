package pt.ua.tqs.alocar.adapters.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import pt.ua.tqs.alocar.application.Caller;
import pt.ua.tqs.alocar.domain.Role;

class AuthenticatedAccountTest {

    private static Jwt.Builder jwt() {
        return Jwt.withTokenValue("token")
                .header("alg", "HS256")
                .issuedAt(Instant.parse("2026-12-07T10:00:00Z"))
                .expiresAt(Instant.parse("2026-12-07T18:00:00Z"));
    }

    @Test
    void readsTheAccountRoleAndScopeFromTheJwtClaims() {
        Jwt token = jwt().subject("42").claim("role", "MANAGER").claim("subfleetId", 5L).build();

        Caller who = AuthenticatedAccount.from(new JwtAuthenticationToken(token, List.of()));

        assertThat(who).isEqualTo(new Caller(42L, Role.MANAGER, null, 5L, null));
    }

    @Test
    void scopeClaimsMayBeIntegersOrLongs() {
        Jwt token = jwt().subject("7").claim("role", "RESIDENT").claim("residentId", 3).build();

        Caller who = AuthenticatedAccount.from(new JwtAuthenticationToken(token, List.of()));

        assertThat(who.residentId()).isEqualTo(3L);
        assertThat(who.role()).isEqualTo(Role.RESIDENT);
    }

    @Test
    void anAuthenticationWithoutAJwtIsRefused() {
        assertThatThrownBy(() -> AuthenticatedAccount.from(new TestingAuthenticationToken("user", "pw")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AuthenticatedAccount.from(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
