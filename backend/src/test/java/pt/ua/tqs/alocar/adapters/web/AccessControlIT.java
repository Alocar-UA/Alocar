package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.TestTokens;
import pt.ua.tqs.alocar.TestcontainersConfiguration;

/**
 * BR12, the whole access matrix (spec §5): every protected endpoint refuses a request without a token
 * (401), each role is refused (403) on the endpoints it may not use, only the public endpoints answer
 * without a token, and an unknown path under /api also needs one (the API is closed by default).
 *
 * <p>Uses the seeded data (Vale da Ria with «Quinta das Acácias» and «Jardim do Rio», Porto Sereno with
 * «Farol Azul», the hub «Hub Bloco A», the scooter TR-001 and the residents) and the demonstration
 * accounts. Every refused write carries a valid body with names marked {@value #MARK}; whatever a wrong
 * answer would have created is removed after each test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class, TestTokens.class})
class AccessControlIT {

    private static final String MARK = "AccessControlIT";

    /** A use that does not exist: the roles below are refused whatever the use is. */
    private static final long NO_USE = 999_999L;

    /** A maintenance ticket that does not exist: the roles below may never close or read it. */
    private static final long NO_TICKET = 999_999L;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestTokens tokens;

    private long valeDaRia;
    private long portoSereno;
    private long acacias;
    private long jardim;
    private long farol;
    private long hubA;
    private long tr001;
    private long tiago;
    private long rita;

    @BeforeEach
    void setUp() {
        valeDaRia = id("SELECT id FROM franchises WHERE city = 'Vale da Ria'");
        portoSereno = id("SELECT id FROM franchises WHERE city = 'Porto Sereno'");
        acacias = id("SELECT min(id) FROM subfleets WHERE name = 'Residencial Quinta das Acácias'");
        jardim = id("SELECT min(id) FROM subfleets WHERE name = 'Condomínio Jardim do Rio'");
        farol = id("SELECT min(id) FROM subfleets WHERE name = 'Residência Farol Azul'");
        hubA = id("SELECT min(id) FROM hubs WHERE name = 'Hub Bloco A'");
        tr001 = id("SELECT id FROM scooters WHERE code = 'TR-001'");
        tiago = id("SELECT min(id) FROM residents WHERE name = 'Tiago Mendes'");
        rita = id("SELECT min(id) FROM residents WHERE name = 'Rita Faria'");
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM accounts WHERE email LIKE ?", "%" + MARK.toLowerCase() + "%");
        jdbc.update("DELETE FROM hubs WHERE name LIKE ?", MARK + "%");
        jdbc.update("DELETE FROM subfleets WHERE name LIKE ?", MARK + "%");
        jdbc.update("DELETE FROM franchises WHERE city LIKE ?", MARK + "%");
    }

    /** Every protected endpoint of the matrix; ids are placeholders, the token is checked first. */
    static Stream<Endpoint> protectedEndpoints() {
        return Stream.of(
                get("/api/v1/me"),
                get("/api/v1/hubs"),
                get("/api/v1/hubs/1/scooters"),
                get("/api/v1/hubs/1/tariff"),
                put("/api/v1/hubs/1/opening-hours", openingHours()),
                post("/api/v1/uses", startUse(1)),
                get("/api/v1/uses/1"),
                post("/api/v1/uses/1/return", hubBody(1)),
                get("/api/v1/residents/1/uses"),
                get("/api/v1/residents/1/payments"),
                get("/api/v1/franchises"),
                post("/api/v1/franchises", newFranchise()),
                post("/api/v1/franchises/1/holder", invite("titular")),
                get("/api/v1/franchises/1/subfleets"),
                post("/api/v1/franchises/1/subfleets", newSubfleet()),
                get("/api/v1/franchises/1/hubs"),
                get("/api/v1/franchises/1/tariff"),
                put("/api/v1/franchises/1/tariff", tariff()),
                get("/api/v1/franchises/1/indicators"),
                get("/api/v1/network/indicators"),
                get("/api/v1/subfleets/1"),
                post("/api/v1/subfleets/1/join-link", null),
                delete("/api/v1/subfleets/1/join-link"),
                post("/api/v1/subfleets/1/manager", invite("gestor")),
                get("/api/v1/subfleets/1/hubs"),
                post("/api/v1/subfleets/1/hubs", newHub()),
                post("/api/v1/hubs/1/scooters", null),
                post("/api/v1/scooters/1/transfers", hubBody(1)),
                get("/api/v1/scooters/1/transfers"),
                post("/api/v1/scooters/1/faults", fault()),
                get("/api/v1/franchises/1/maintenance-tickets"),
                get("/api/v1/subfleets/1/maintenance-tickets"),
                get("/api/v1/maintenance-tickets/1"),
                post("/api/v1/maintenance-tickets/1/close", null),
                get("/api/v1/franchises/1/scooter-positions"),
                get("/api/v1/subfleets/1/scooter-positions"),
                get("/api/v1/franchises/1/alerts"),
                get("/api/v1/subfleets/1/alerts"),
                post("/api/v1/alerts/1/recovery", null),
                post("/api/v1/alerts/1/loss", null),
                post("/api/v1/alerts/1/dismissal", null),
                post("/api/v1/alerts/1/ticket", null),
                get("/api/v1/alerts/1/route"),
                get("/api/v1/franchises/1/overdue-uses"),
                get("/api/v1/subfleets/1/overdue-uses"),
                post("/api/v1/uses/1/loss", null),
                post("/api/v1/uses/1/loss-waiver", null),
                post("/api/v1/uses/1/lost-scooter-return", null));
    }

    @ParameterizedTest
    @MethodSource("protectedEndpoints")
    void protectedEndpointNeedsToken(Endpoint endpoint) {
        assertThat(call(endpoint, null)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void invalidTokenIsUnauthorized() {
        assertThat(call(get("/api/v1/hubs"), "Bearer not-a-valid-token")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void unknownApiPathNeedsToken() {
        assertThat(call(get("/api/v1/nao-existe"), null)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void pathsOutsideTheApiAreClosed() {
        assertThat(call(get("/actuator/info"), null)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(call(get("/actuator/info"), tokens.franchisor())).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void publicEndpointsNeedNoToken() {
        String email = jdbc.queryForObject("SELECT email FROM accounts WHERE role = 'FRANCHISOR'", String.class);
        Endpoint login = post(
                "/api/v1/auth/login",
                "{\"email\": \"%s\", \"password\": \"demo-password-for-tests-only\"}".formatted(email));
        Endpoint activation = post(
                "/api/v1/activations",
                "{\"token\": \"desconhecido\", \"password\": \"uma frase longa qualquer de teste\"}");

        assertThat(call(login, null)).hasStatus(HttpStatus.OK);
        assertThat(call(activation, null)).hasStatus(HttpStatus.GONE);
        assertThat(call(post("/api/v1/residents", "{}"), null)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(call(get("/actuator/health"), null)).hasStatus(HttpStatus.OK);
        assertThat(call(get("/v3/api-docs"), null)).hasStatus(HttpStatus.OK);
    }

    @Test
    void everyRoleReadsItsOwnAccount() {
        for (String authorization :
                List.of(residentToken(tiago), tokens.manager(), tokens.franchisee(), tokens.franchisor())) {
            assertThat(call(get("/api/v1/me"), authorization)).hasStatus(HttpStatus.OK);
        }
    }

    /** US03: the tariff of a hub is read by everyone whose scope holds the hub (readHub). */
    @Test
    @Requirement("SCRUM-91")
    void everyRoleInScopeReadsTheTariffOfTheHub() {
        for (String authorization :
                List.of(residentToken(tiago), tokens.manager(), tokens.franchisee(), tokens.franchisor())) {
            assertThat(call(get("/api/v1/hubs/%d/tariff".formatted(hubA)), authorization)).hasStatus(HttpStatus.OK);
        }
    }

    @Test
    void residentCannotUseTheseEndpoints() {
        assertForbidden(residentToken(tiago), List.of(
                put("/api/v1/hubs/%d/opening-hours".formatted(hubA), openingHours()),
                get("/api/v1/residents/%d/uses".formatted(rita)),
                get("/api/v1/residents/%d/payments".formatted(rita)),
                get("/api/v1/franchises"),
                post("/api/v1/franchises", newFranchise()),
                post("/api/v1/franchises/%d/holder".formatted(valeDaRia), invite("titular")),
                get("/api/v1/franchises/%d/subfleets".formatted(valeDaRia)),
                post("/api/v1/franchises/%d/subfleets".formatted(valeDaRia), newSubfleet()),
                get("/api/v1/franchises/%d/hubs".formatted(valeDaRia)),
                get("/api/v1/franchises/%d/tariff".formatted(valeDaRia)),
                put("/api/v1/franchises/%d/tariff".formatted(valeDaRia), tariff()),
                get("/api/v1/franchises/%d/indicators".formatted(valeDaRia)),
                get("/api/v1/network/indicators"),
                get("/api/v1/subfleets/%d".formatted(acacias)),
                post("/api/v1/subfleets/%d/join-link".formatted(acacias), null),
                delete("/api/v1/subfleets/%d/join-link".formatted(acacias)),
                post("/api/v1/subfleets/%d/manager".formatted(acacias), invite("gestor")),
                get("/api/v1/subfleets/%d/hubs".formatted(acacias)),
                post("/api/v1/subfleets/%d/hubs".formatted(acacias), newHub()),
                post("/api/v1/hubs/%d/scooters".formatted(hubA), null),
                post("/api/v1/scooters/%d/transfers".formatted(tr001), hubBody(hubA)),
                get("/api/v1/scooters/%d/transfers".formatted(tr001)),
                get("/api/v1/franchises/%d/maintenance-tickets".formatted(valeDaRia)),
                get("/api/v1/subfleets/%d/maintenance-tickets".formatted(acacias)),
                get("/api/v1/maintenance-tickets/%d".formatted(NO_TICKET)),
                post("/api/v1/maintenance-tickets/%d/close".formatted(NO_TICKET), null)));
    }

    @Test
    void managerCannotUseTheseEndpoints() {
        assertForbidden(tokens.manager(), List.of(
                post("/api/v1/scooters/%d/faults".formatted(tr001), fault()),
                post("/api/v1/uses", startUse(tr001)),
                get("/api/v1/uses/%d".formatted(NO_USE)),
                post("/api/v1/uses/%d/return".formatted(NO_USE), hubBody(hubA)),
                get("/api/v1/residents/%d/uses".formatted(tiago)),
                get("/api/v1/residents/%d/payments".formatted(tiago)),
                get("/api/v1/franchises"),
                post("/api/v1/franchises", newFranchise()),
                post("/api/v1/franchises/%d/holder".formatted(valeDaRia), invite("titular")),
                get("/api/v1/franchises/%d/subfleets".formatted(valeDaRia)),
                post("/api/v1/franchises/%d/subfleets".formatted(valeDaRia), newSubfleet()),
                get("/api/v1/franchises/%d/hubs".formatted(valeDaRia)),
                get("/api/v1/franchises/%d/tariff".formatted(valeDaRia)),
                put("/api/v1/franchises/%d/tariff".formatted(valeDaRia), tariff()),
                get("/api/v1/franchises/%d/indicators".formatted(valeDaRia)),
                get("/api/v1/network/indicators"),
                get("/api/v1/subfleets/%d".formatted(jardim)),
                post("/api/v1/subfleets/%d/join-link".formatted(acacias), null),
                delete("/api/v1/subfleets/%d/join-link".formatted(acacias)),
                post("/api/v1/subfleets/%d/manager".formatted(acacias), invite("gestor")),
                get("/api/v1/subfleets/%d/hubs".formatted(jardim)),
                post("/api/v1/subfleets/%d/hubs".formatted(acacias), newHub()),
                post("/api/v1/hubs/%d/scooters".formatted(hubA), null),
                post("/api/v1/scooters/%d/transfers".formatted(tr001), hubBody(hubA)),
                get("/api/v1/scooters/%d/transfers".formatted(tr001)),
                get("/api/v1/franchises/%d/maintenance-tickets".formatted(valeDaRia)),
                get("/api/v1/subfleets/%d/maintenance-tickets".formatted(jardim)),
                post("/api/v1/maintenance-tickets/%d/close".formatted(NO_TICKET), null)));
    }

    @Test
    void franchiseeCannotUseTheseEndpoints() {
        assertForbidden(tokens.franchisee(), List.of(
                post("/api/v1/scooters/%d/faults".formatted(tr001), fault()),
                post("/api/v1/uses", startUse(tr001)),
                post("/api/v1/uses/%d/return".formatted(NO_USE), hubBody(hubA)),
                post("/api/v1/franchises", newFranchise()),
                post("/api/v1/franchises/%d/holder".formatted(portoSereno), invite("titular")),
                get("/api/v1/franchises/%d/subfleets".formatted(portoSereno)),
                post("/api/v1/franchises/%d/subfleets".formatted(portoSereno), newSubfleet()),
                get("/api/v1/franchises/%d/hubs".formatted(portoSereno)),
                get("/api/v1/franchises/%d/tariff".formatted(portoSereno)),
                put("/api/v1/franchises/%d/tariff".formatted(portoSereno), tariff()),
                get("/api/v1/franchises/%d/indicators".formatted(portoSereno)),
                get("/api/v1/network/indicators"),
                get("/api/v1/subfleets/%d".formatted(farol)),
                post("/api/v1/subfleets/%d/join-link".formatted(farol), null),
                delete("/api/v1/subfleets/%d/join-link".formatted(farol)),
                post("/api/v1/subfleets/%d/manager".formatted(farol), invite("gestor")),
                get("/api/v1/subfleets/%d/hubs".formatted(farol)),
                post("/api/v1/subfleets/%d/hubs".formatted(farol), newHub()),
                get("/api/v1/franchises/%d/maintenance-tickets".formatted(portoSereno)),
                get("/api/v1/subfleets/%d/maintenance-tickets".formatted(farol))));
    }

    @Test
    void franchisorCannotUseTheseEndpoints() {
        assertForbidden(tokens.franchisor(), List.of(
                put("/api/v1/hubs/%d/opening-hours".formatted(hubA), openingHours()),
                post("/api/v1/scooters/%d/faults".formatted(tr001), fault()),
                post("/api/v1/uses", startUse(tr001)),
                get("/api/v1/uses/%d".formatted(NO_USE)),
                post("/api/v1/uses/%d/return".formatted(NO_USE), hubBody(hubA)),
                get("/api/v1/residents/%d/uses".formatted(tiago)),
                get("/api/v1/residents/%d/payments".formatted(tiago)),
                post("/api/v1/franchises/%d/subfleets".formatted(valeDaRia), newSubfleet()),
                put("/api/v1/franchises/%d/tariff".formatted(valeDaRia), tariff()),
                post("/api/v1/subfleets/%d/join-link".formatted(acacias), null),
                delete("/api/v1/subfleets/%d/join-link".formatted(acacias)),
                post("/api/v1/subfleets/%d/manager".formatted(acacias), invite("gestor")),
                post("/api/v1/subfleets/%d/hubs".formatted(acacias), newHub()),
                post("/api/v1/hubs/%d/scooters".formatted(hubA), null),
                post("/api/v1/scooters/%d/transfers".formatted(tr001), hubBody(hubA)),
                post("/api/v1/maintenance-tickets/%d/close".formatted(NO_TICKET), null)));
    }

    /** US15: the indicators are read by the franchisee of the franchise and by the franchisor. */
    @Test
    @Requirement("SCRUM-103")
    void franchiseeOfTheFranchiseAndFranchisorReadTheIndicators() {
        Endpoint valeDaRiaIndicators = get("/api/v1/franchises/%d/indicators".formatted(valeDaRia));
        Endpoint portoSerenoIndicators = get("/api/v1/franchises/%d/indicators".formatted(portoSereno));

        assertThat(call(valeDaRiaIndicators, tokens.franchisee())).hasStatus(HttpStatus.OK);
        assertThat(call(valeDaRiaIndicators, tokens.franchisor())).hasStatus(HttpStatus.OK);
        assertThat(call(portoSerenoIndicators, tokens.franchisor())).hasStatus(HttpStatus.OK);
    }

    /** US17: only the franchisor compares the franchises of the network. */
    @Test
    @Requirement("SCRUM-105")
    void franchisorReadsTheIndicatorsOfTheNetwork() {
        assertThat(call(get("/api/v1/network/indicators"), tokens.franchisor())).hasStatus(HttpStatus.OK);
    }

    // --- helpers ---

    /** A request in the matrix; the body, when there is one, is valid, so only the access decides. */
    record Endpoint(HttpMethod method, String uri, String body) {
        @Override
        public String toString() {
            return method + " " + uri;
        }
    }

    private static Endpoint get(String uri) {
        return new Endpoint(HttpMethod.GET, uri, null);
    }

    private static Endpoint post(String uri, String body) {
        return new Endpoint(HttpMethod.POST, uri, body);
    }

    private static Endpoint put(String uri, String body) {
        return new Endpoint(HttpMethod.PUT, uri, body);
    }

    private static Endpoint delete(String uri) {
        return new Endpoint(HttpMethod.DELETE, uri, null);
    }

    private static String openingHours() {
        return "{\"openDays\": [\"MONDAY\"], \"openingTime\": \"08:00\", \"closingTime\": \"20:00\"}";
    }

    private static String startUse(long scooterId) {
        return "{\"scooterId\": %d, \"durationMinutes\": 30}".formatted(scooterId);
    }

    /** US07: reporting a fault is for residents only. */
    private static String fault() {
        return "{\"description\": \"Pneu furado\"}";
    }

    private static String hubBody(long hubId) {
        return "{\"hubId\": %d}".formatted(hubId);
    }

    private static String newFranchise() {
        return "{\"city\": \"%s cidade\", \"holderEmail\": \"titular@%s.exemplo\"}"
                .formatted(MARK, MARK.toLowerCase());
    }

    private static String invite(String who) {
        return "{\"email\": \"%s@%s.exemplo\"}".formatted(who, MARK.toLowerCase());
    }

    private static String newSubfleet() {
        return "{\"name\": \"%s subfrota\"}".formatted(MARK);
    }

    private static String newHub() {
        return "{\"name\": \"%s hub\", \"block\": \"Entrada\", \"capacity\": 4}".formatted(MARK);
    }

    private static String tariff() {
        return "{\"ratePerMinuteCents\": 9, \"finePerLateMinuteCents\": 99}";
    }

    /** 403 from @PreAuthorize, as application/problem+json with the same detail everywhere. */
    private void assertForbidden(String authorization, List<Endpoint> endpoints) {
        SoftAssertions softly = new SoftAssertions();
        for (Endpoint endpoint : endpoints) {
            MockHttpServletResponse response = call(endpoint, authorization).getResponse();
            softly.assertThat(response.getStatus()).as(endpoint.toString()).isEqualTo(HttpStatus.FORBIDDEN.value());
            softly.assertThat(response.getContentType())
                    .as(endpoint + " content type")
                    .startsWith(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            softly.assertThat(contentOf(response))
                    .as(endpoint + " detail")
                    .contains("\"detail\":\"Sem permissão para este recurso\"");
        }
        softly.assertAll();
    }

    private static String contentOf(MockHttpServletResponse response) {
        try {
            return response.getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private MvcTestResult call(Endpoint endpoint, String authorization) {
        MockMvcTester.MockMvcRequestBuilder request = mvc.method(endpoint.method()).uri(endpoint.uri());
        if (endpoint.body() != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(endpoint.body());
        }
        if (authorization != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        return request.exchange();
    }

    private String residentToken(long residentId) {
        return tokens.resident(
                jdbc.queryForObject("SELECT email FROM residents WHERE id = ?", String.class, residentId));
    }

    private long id(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        assertThat(value).isNotNull();
        return value;
    }
}
