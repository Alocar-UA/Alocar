package pt.ua.tqs.alocar.adapters.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import com.nimbusds.jwt.SignedJWT;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.domain.Account;

/** BR12: the JWT issued on login, checked with the same encoder and decoder beans the app uses. */
class TokenIssuerTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");

    private final SecurityProperties properties =
            new SecurityProperties("test-only-jwt-secret-for-the-unit-tests-0123", Duration.ofHours(8));
    private final SecurityConfiguration configuration = new SecurityConfiguration();
    private MutableClock clock;
    private TokenIssuer issuer;
    private JwtDecoder decoder;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(NOW, ZoneId.of("Europe/Lisbon"));
        issuer = new TokenIssuer(configuration.jwtEncoder(properties), clock, properties);
        decoder = configuration.jwtDecoder(properties, clock);
    }

    private static Account withId(Account account, long id) {
        ReflectionTestUtils.setField(account, "id", id);
        return account;
    }

    @Test
    void tokenCarriesTheAccountRoleAndScope() {
        Account manager = withId(Account.invitedManager(5L, "gestor@alocar.demo", NOW), 42L);

        Jwt jwt = decoder.decode(issuer.issue(manager).token());

        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getClaimAsString("role")).isEqualTo("MANAGER");
        assertThat(((Number) jwt.getClaim("subfleetId")).longValue()).isEqualTo(5L);
        assertThat(jwt.hasClaim("residentId")).isFalse();
        assertThat(jwt.hasClaim("franchiseId")).isFalse();
    }

    @Test
    void residentAndFranchiseeTokensCarryTheirOwnScopeClaim() {
        Jwt resident = decoder.decode(issuer.issue(withId(Account.resident(3L, "r@exemplo.pt", "h", NOW), 1L)).token());
        Jwt franchisee =
                decoder.decode(issuer.issue(withId(Account.invitedFranchisee(9L, "f@alocar.demo", NOW), 2L)).token());

        assertThat(((Number) resident.getClaim("residentId")).longValue()).isEqualTo(3L);
        assertThat(resident.getClaimAsString("role")).isEqualTo("RESIDENT");
        assertThat(((Number) franchisee.getClaim("franchiseId")).longValue()).isEqualTo(9L);
        assertThat(franchisee.getClaimAsString("role")).isEqualTo("FRANCHISEE");
    }

    @Test
    void tokenExpiresEightHoursAfterIssue() {
        IssuedToken issued = issuer.issue(withId(Account.invitedManager(5L, "gestor@alocar.demo", NOW), 42L));

        Jwt jwt = decoder.decode(issued.token());

        assertThat(issued.expiresAt()).isEqualTo(NOW.plus(Duration.ofHours(8)));
        assertThat(jwt.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofHours(8)));
        assertThat(jwt.getIssuedAt()).isEqualTo(NOW);
    }

    @Test
    void tokenIsSignedWithHs256() throws Exception {
        IssuedToken issued = issuer.issue(withId(Account.invitedManager(5L, "gestor@alocar.demo", NOW), 42L));

        assertThat(SignedJWT.parse(issued.token()).getHeader().getAlgorithm().getName()).isEqualTo("HS256");
    }

    @Test
    void decoderRefusesAnExpiredToken() {
        IssuedToken issued = issuer.issue(withId(Account.invitedManager(5L, "gestor@alocar.demo", NOW), 42L));

        clock.advanceMinutes(8 * 60 + 2);

        assertThatThrownBy(() -> decoder.decode(issued.token())).isInstanceOf(JwtValidationException.class);
    }

    @Test
    @Requirement("SCRUM-361")
    void decoderRefusesATokenOneSecondAfterItExpiresWithoutClockSkew() {
        IssuedToken issued = issuer.issue(withId(Account.invitedManager(5L, "gestor@alocar.demo", NOW), 42L));

        clock.advanceSeconds(Duration.ofHours(8).toSeconds());
        assertThat(decoder.decode(issued.token()).getExpiresAt()).isEqualTo(issued.expiresAt());

        clock.advanceSeconds(1);
        assertThatThrownBy(() -> decoder.decode(issued.token())).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void decoderRefusesATokenSignedWithAnotherKey() {
        SecurityProperties other =
                new SecurityProperties("another-test-only-secret-of-32-bytes-or-more", Duration.ofHours(8));
        String foreign = new TokenIssuer(configuration.jwtEncoder(other), clock, other)
                .issue(withId(Account.invitedManager(5L, "gestor@alocar.demo", NOW), 42L))
                .token();

        assertThatThrownBy(() -> decoder.decode(foreign)).isInstanceOf(JwtException.class);
    }
}
