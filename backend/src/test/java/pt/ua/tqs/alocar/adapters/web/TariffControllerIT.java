package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.TestTokens;
import pt.ua.tqs.alocar.TestcontainersConfiguration;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;

/**
 * US14 through HTTP, service, JPA and Flyway on a real PostgreSQL. Each test has its own franchises,
 * each with its franchisee (BR12), who makes the requests. US03: a resident reads the tariff of a hub
 * of their residence, in a franchise of its own.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestTokens.class})
class TariffControllerIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private TestTokens tokens;

    private final Map<Long, Account> franchiseeOf = new HashMap<>();

    private long portoSereno;
    private long serraClara;

    @BeforeEach
    void setUp() {
        portoSereno = newFranchise("Porto Sereno (teste US14)");
        serraClara = newFranchise("Serra Clara (teste US14)");
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM accounts WHERE email LIKE '%@us14.teste.exemplo.pt'");
        jdbc.update("DELETE FROM residents WHERE email LIKE '%@us14.teste.exemplo.pt'");
        jdbc.update("DELETE FROM hubs WHERE subfleet_id IN (SELECT s.id FROM subfleets s"
                + " JOIN franchises f ON f.id = s.franchise_id WHERE f.city LIKE '%(teste US14)')");
        jdbc.update("DELETE FROM subfleets WHERE franchise_id IN"
                + " (SELECT id FROM franchises WHERE city LIKE '%(teste US14)')");
        jdbc.update("DELETE FROM franchises WHERE city LIKE '%(teste US14)'");
    }

    @Test
    @Requirement("SCRUM-102")
    void newFranchiseHasTheNetworkTariff() {
        assertTariff(portoSereno, 5, 20);
    }

    @Test
    @Requirement("SCRUM-102")
    void definedTariffIsStoredAndOnlyAffectsThatFranchise() {
        MvcTestResult result = define(portoSereno, "7", "35");

        assertThat(result).hasStatus(200);
        assertThat(result).bodyJson().extractingPath("$.ratePerMinuteCents").isEqualTo(7);
        assertThat(result).bodyJson().extractingPath("$.finePerLateMinuteCents").isEqualTo(35);
        assertTariff(portoSereno, 7, 35);
        assertTariff(serraClara, 5, 20);
    }

    @Test
    @Requirement("SCRUM-102")
    void definingAgainReplacesTheTariffUpToTheLimits() {
        assertThat(define(portoSereno, "7", "35")).hasStatus(200);

        assertThat(define(portoSereno, "0", "10000")).hasStatus(200);
        assertTariff(portoSereno, 0, 10_000);
        assertThat(define(portoSereno, "10000", "0")).hasStatus(200);
        assertTariff(portoSereno, 10_000, 0);
    }

    /** Fractions are refused, not cut: 7.9 cents must not become 7 without the franchisee noticing. */
    @Test
    @Requirement("SCRUM-102")
    void invalidValuesAreABadRequestAndTheTariffStays() {
        assertThat(define(serraClara, "7", "35")).hasStatus(200);

        for (String invalid : List.of("-1", "10001", "7.9", "99999999999999999999", "\"cinco\"", "null")) {
            assertThat(define(serraClara, invalid, "20")).as("rate " + invalid).hasStatus(400);
            assertThat(define(serraClara, "5", invalid)).as("fine " + invalid).hasStatus(400);
        }
        assertTariff(serraClara, 7, 35);
    }

    @Test
    @Requirement("SCRUM-102")
    void bothValuesAreRequired() {
        assertThat(put(serraClara, "{\"ratePerMinuteCents\": 7}")).hasStatus(400);
        assertThat(put(serraClara, "{\"finePerLateMinuteCents\": 35}")).hasStatus(400);
        assertTariff(serraClara, 5, 20);
    }

    @Test
    @Requirement("SCRUM-102")
    void tariffOfAnUnknownFranchiseIsNotFound() {
        assertThat(mvc.get()
                        .uri("/api/v1/franchises/999999/tariff")
                        .header(HttpHeaders.AUTHORIZATION, authorizationFor(portoSereno))
                        .exchange())
                .hasStatus(404);
        String body = "{\"ratePerMinuteCents\": 7, \"finePerLateMinuteCents\": 35}";
        assertThat(put(999_999L, authorizationFor(portoSereno), body)).hasStatus(404);
    }

    /** Definition of done: the API documentation shows the new operations. */
    @Test
    @Requirement("SCRUM-102")
    void tariffOperationsAreDocumented() {
        assertThat(mvc.get().uri("/v3/api-docs").exchange())
                .bodyJson()
                .extractingPath("$.paths['/api/v1/franchises/{franchiseId}/tariff']")
                .asMap()
                .containsKeys("get", "put");
    }

    @Test
    @Requirement("SCRUM-91")
    void residentReadsTheTariffOfAHubOfTheirResidence() {
        assertThat(define(portoSereno, "7", "35")).hasStatus(200);
        long hub = newHub(newSubfleet(portoSereno, "Residência Maré"));
        String resident = newResident(subfleetOf(hub), "ana.mare");

        MvcTestResult result = hubTariff(hub, resident);

        assertThat(result).hasStatus(200);
        assertThat(result).bodyJson().extractingPath("$.hubId").asNumber().isEqualTo((int) hub);
        assertThat(result).bodyJson().extractingPath("$.ratePerMinuteCents").isEqualTo(7);
        assertThat(result).bodyJson().extractingPath("$.finePerLateMinuteCents").isEqualTo(35);
        assertThat(result).bodyJson().extractingPath("$.fineThresholdMinutes").isEqualTo(10);
        assertThat(result).bodyJson().extractingPath("$.minDurationMinutes").isEqualTo(10);
        assertThat(result).bodyJson().extractingPath("$.maxDurationMinutes").isEqualTo(480);
    }

    @Test
    @Requirement("SCRUM-91")
    void hubOfAFranchiseThatSetNothingHasTheNetworkTariff() {
        long hub = newHub(newSubfleet(serraClara, "Condomínio Pinhal"));

        MvcTestResult result = hubTariff(hub, newResident(subfleetOf(hub), "rui.pinhal"));

        assertThat(result).hasStatus(200);
        assertThat(result).bodyJson().extractingPath("$.ratePerMinuteCents").isEqualTo(5);
        assertThat(result).bodyJson().extractingPath("$.finePerLateMinuteCents").isEqualTo(20);
    }

    /** BR12: only residents of the hub's residence; the others of the same franchise are refused. */
    @Test
    @Requirement("SCRUM-91")
    void residentOfAnotherResidenceCannotReadTheTariffOfTheHub() {
        long hub = newHub(newSubfleet(portoSereno, "Residência Maré"));
        String neighbour = newResident(newSubfleet(portoSereno, "Residência Duna"), "eva.duna");

        assertThat(hubTariff(hub, neighbour)).hasStatus(403);
    }

    @Test
    @Requirement("SCRUM-91")
    void tariffOfAHubNeedsAToken() {
        long hub = newHub(newSubfleet(portoSereno, "Residência Maré"));

        assertThat(hubTariff(hub, null)).hasStatus(401);
    }

    @Test
    @Requirement("SCRUM-91")
    void tariffOfAnUnknownHubIsNotFound() {
        String resident = newResident(newSubfleet(portoSereno, "Residência Maré"), "ana.mare");

        assertThat(hubTariff(999_999L, resident)).hasStatus(404);
    }

    @Test
    @Requirement("SCRUM-91")
    void hubTariffIsDocumented() {
        assertThat(mvc.get().uri("/v3/api-docs").exchange())
                .bodyJson()
                .extractingPath("$.paths['/api/v1/hubs/{hubId}/tariff']")
                .asMap()
                .containsKeys("get");
    }

    private long newSubfleet(long franchiseId, String name) {
        return jdbc.queryForObject(
                "INSERT INTO subfleets (franchise_id, name, join_token) VALUES (?, ?, gen_random_uuid()::text)"
                        + " RETURNING id",
                Long.class,
                franchiseId,
                name);
    }

    /** A hub without hours, so always open. */
    private long newHub(long subfleetId) {
        return jdbc.queryForObject(
                "INSERT INTO hubs (name, block, capacity, subfleet_id) VALUES ('Hub Maré', 'A', 4, ?) RETURNING id",
                Long.class,
                subfleetId);
    }

    private long subfleetOf(long hubId) {
        return jdbc.queryForObject("SELECT subfleet_id FROM hubs WHERE id = ?", Long.class, hubId);
    }

    /** A resident of the subfleet with an account; returns the Authorization header value. */
    private String newResident(long subfleetId, String name) {
        String email = name + "@us14.teste.exemplo.pt";
        long id = jdbc.queryForObject(
                "INSERT INTO residents (name, email, subfleet_id) VALUES (?, ?, ?) RETURNING id",
                Long.class,
                name,
                email,
                subfleetId);
        return tokens.forAccount(accounts.save(Account.resident(id, email, null, Instant.now())));
    }

    private MvcTestResult hubTariff(long hubId, String authorization) {
        MockMvcTester.MockMvcRequestBuilder request = mvc.get().uri("/api/v1/hubs/{id}/tariff", hubId);
        if (authorization != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        return request.exchange();
    }

    /** A franchise and its franchisee's account (BR12). */
    private long newFranchise(String city) {
        long id = jdbc.queryForObject("INSERT INTO franchises (city) VALUES (?) RETURNING id", Long.class, city);
        franchiseeOf.put(id, accounts.save(Account.invitedFranchisee(
                id, "franqueado." + id + "@us14.teste.exemplo.pt", Instant.now())));
        return id;
    }

    private String authorizationFor(long franchiseId) {
        return tokens.forAccount(franchiseeOf.get(franchiseId));
    }

    private MvcTestResult define(long franchiseId, String rate, String fine) {
        return put(
                franchiseId,
                "{\"ratePerMinuteCents\": %s, \"finePerLateMinuteCents\": %s}".formatted(rate, fine));
    }

    private MvcTestResult put(long franchiseId, String body) {
        return put(franchiseId, authorizationFor(franchiseId), body);
    }

    private MvcTestResult put(long franchiseId, String authorization, String body) {
        return mvc.put()
                .uri("/api/v1/franchises/{id}/tariff", franchiseId)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    private void assertTariff(long franchiseId, int rate, int fine) {
        MvcTestResult result =
                mvc.get()
                        .uri("/api/v1/franchises/{id}/tariff", franchiseId)
                        .header(HttpHeaders.AUTHORIZATION, authorizationFor(franchiseId))
                        .exchange();
        assertThat(result).hasStatus(200);
        assertThat(result).bodyJson().extractingPath("$.franchiseId").asNumber().isEqualTo((int) franchiseId);
        assertThat(result).bodyJson().extractingPath("$.ratePerMinuteCents").isEqualTo(rate);
        assertThat(result).bodyJson().extractingPath("$.finePerLateMinuteCents").isEqualTo(fine);
    }
}
