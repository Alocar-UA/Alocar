package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.TestTokens;
import pt.ua.tqs.alocar.TestcontainersConfiguration;

/**
 * BR12, resident side: the resident of a use comes from the token, and uses and payments are read
 * only by their owner and by the franchisee of the resident's franchise (Vale da Ria). Uses the
 * seeded residents of Quinta das Acácias; each test removes the uses it created.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class, TestTokens.class})
class ResidentAccessIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TestTokens tokens;

    @Autowired
    private JwtEncoder jwtEncoder;

    private long tiago;
    private String tiagoEmail;
    private String ritaEmail;
    private long tr001;
    private long hubA;

    @BeforeEach
    void setUp() {
        clock.setLocal(2026, 11, 23, 8, 35);
        tiago = jdbc.queryForObject("SELECT id FROM residents WHERE name = 'Tiago Mendes'", Long.class);
        tiagoEmail = jdbc.queryForObject("SELECT email FROM residents WHERE id = ?", String.class, tiago);
        ritaEmail = jdbc.queryForObject("SELECT email FROM residents WHERE name = 'Rita Faria'", String.class);
        tr001 = jdbc.queryForObject("SELECT id FROM scooters WHERE code = 'TR-001'", Long.class);
        hubA = jdbc.queryForObject("SELECT id FROM hubs WHERE name = 'Hub Bloco A'", Long.class);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM payments");
        jdbc.update("DELETE FROM uses");
        jdbc.update("UPDATE scooters SET status = 'AVAILABLE' WHERE status = 'IN_USE'");
    }

    @Test
    @Requirement({"SCRUM-361", "SCRUM-91"})
    void residentStartsAUseWithoutSayingWhoAndItIsTheirs() {
        MvcTestResult started = startUse(tokens.resident(tiagoEmail));

        assertThat(started).hasStatus(HttpStatus.CREATED);
        assertThat(started).bodyJson().extractingPath("$.residentId").asNumber().isEqualTo((int) tiago);
        assertThat(jdbc.queryForObject("SELECT resident_id FROM uses WHERE scooter_id = ?", Long.class, tr001))
                .isEqualTo(tiago);
    }

    @Test
    @Requirement("SCRUM-361")
    void anotherResidentCannotReadOrReturnTheUse() {
        long useId = useOfTiago();
        String rita = tokens.resident(ritaEmail);

        assertThat(mvc.get().uri("/api/v1/uses/{id}", useId).header(HttpHeaders.AUTHORIZATION, rita))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(returnUse(useId, rita)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(jdbc.queryForObject("SELECT ended_at IS NULL FROM uses WHERE id = ?", Boolean.class, useId))
                .isTrue();
    }

    @Test
    @Requirement("SCRUM-361")
    void anotherResidentCannotReadTheHistoryOrThePayments() {
        String rita = tokens.resident(ritaEmail);

        assertThat(get("/api/v1/residents/{id}/uses", tiago, rita)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get("/api/v1/residents/{id}/payments", tiago, rita)).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    @Requirement("SCRUM-361")
    void franchiseeOfTheResidentsFranchiseReadsTheirUsesAndPayments() {
        long useId = useOfTiago();
        String franchisee = tokens.franchisee();

        assertThat(get("/api/v1/residents/{id}/uses", tiago, franchisee)).hasStatus(HttpStatus.OK);
        assertThat(get("/api/v1/residents/{id}/payments", tiago, franchisee)).hasStatus(HttpStatus.OK);
        assertThat(get("/api/v1/uses/{id}", useId, franchisee)).hasStatus(HttpStatus.OK);
    }

    @Test
    @Requirement("SCRUM-361")
    void franchiseeCannotStartOrReturnUsesOnBehalfOfAResident() {
        assertThat(startUse(tokens.franchisee())).hasStatus(HttpStatus.FORBIDDEN);

        long useId = useOfTiago();
        assertThat(returnUse(useId, tokens.franchisee())).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    @Requirement("SCRUM-361")
    void managerCannotReadTheResidentsHistory() {
        String manager = tokens.manager();

        assertThat(get("/api/v1/residents/{id}/uses", tiago, manager)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get("/api/v1/residents/{id}/payments", tiago, manager)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(startUse(manager)).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    @Requirement("SCRUM-361")
    void withoutATokenEveryUseEndpointIsUnauthorized() {
        long useId = useOfTiago();

        assertThat(startUse(null)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(get("/api/v1/uses/{id}", useId, null)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(returnUse(useId, null)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(get("/api/v1/residents/{id}/uses", tiago, null)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(get("/api/v1/residents/{id}/payments", tiago, null)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    /** A RESIDENT token without the residentId claim says nobody: no use is started (never a 500). */
    @Test
    @Requirement("SCRUM-361")
    void residentTokenWithoutResidentIdCannotStartAUse() {
        // Other tests share this database, so compare before and after instead of expecting none.
        int usesBefore = jdbc.queryForObject("SELECT count(*) FROM uses", Integer.class);
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject("999999")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(600))
                .claim("role", "RESIDENT")
                .build();
        String token = jwtEncoder
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();

        assertThat(startUse("Bearer " + token)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM uses", Integer.class)).isEqualTo(usesBefore);
    }

    private long useOfTiago() {
        MvcTestResult started = startUse(tokens.resident(tiagoEmail));
        assertThat(started).hasStatus(HttpStatus.CREATED);
        return jdbc.queryForObject("SELECT id FROM uses WHERE resident_id = ?", Long.class, tiago);
    }

    private MvcTestResult startUse(String authorization) {
        var request = mvc.post()
                .uri("/api/v1/uses")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"scooterId\": %d, \"durationMinutes\": 60}".formatted(tr001));
        if (authorization != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        return request.exchange();
    }

    private MvcTestResult returnUse(long useId, String authorization) {
        var request = mvc.post()
                .uri("/api/v1/uses/{id}/return", useId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"hubId\": " + hubA + "}");
        if (authorization != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        return request.exchange();
    }

    private MvcTestResult get(String uri, long id, String authorization) {
        var request = mvc.get().uri(uri, id);
        if (authorization != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        return request.exchange();
    }
}
