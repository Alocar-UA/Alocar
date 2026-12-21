package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.util.List;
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
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.TestTokens;
import pt.ua.tqs.alocar.TestcontainersConfiguration;
import pt.ua.tqs.alocar.application.TelemetryService;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;

/**
 * US12 through HTTP, services and JPA on a real PostgreSQL, with the seeded residence (Quinta das
 * Acácias, whose hubs are on the map since V17). Readings are fed through the telemetry service, as the
 * MQTT listener does. BR12: the demo franchisee sees the map and the alerts of the franchise and acts on
 * them; the manager of the residence only reads those of the residence; the franchisor only reads; the
 * route of a possible theft is the franchisee's only. Each test puts the scooters back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class, TestTokens.class})
class LiveMapControllerIT {

    private static final String TIAGO = "tiago.mendes.1@exemplo.pt";
    private static final String OTHER_FRANCHISEE = "franqueado.livemapcontrollerit@exemplo.pt";
    /** About 1 km from the hubs of the residence. */
    private static final double FAR_LATITUDE = 40.6400;
    private static final double FAR_LONGITUDE = -8.6500;
    /** Hub Garagem Central (V17). */
    private static final double GARAGEM_LATITUDE = 40.6304;
    private static final double GARAGEM_LONGITUDE = -8.6576;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TestTokens tokens;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private TelemetryService telemetry;

    private long franchise;
    private long acacias;
    private long jardim;
    private long tr001;
    private long tr004;
    private long tr005;

    /** The hub whose capacity a test changed, and its capacity before (restored after the test). */
    private Long filledHub;
    private int filledHubCapacity;

    @BeforeEach
    void setUp() {
        clock.setLocal(2026, 11, 23, 8, 35);
        franchise = id("SELECT franchise_id FROM subfleets WHERE name = 'Residencial Quinta das Acácias'");
        acacias = id("SELECT min(id) FROM subfleets WHERE name = 'Residencial Quinta das Acácias'");
        jardim = id("SELECT min(id) FROM subfleets WHERE name = 'Condomínio Jardim do Rio'");
        tr001 = id("SELECT id FROM scooters WHERE code = 'TR-001'");
        tr004 = id("SELECT id FROM scooters WHERE code = 'TR-004'");
        tr005 = id("SELECT id FROM scooters WHERE code = 'TR-005'");
        cleanUp();
    }

    @AfterEach
    void cleanUp() {
        Object[] ours = {tr001, tr004, tr005};
        jdbc.update("DELETE FROM scooter_alerts WHERE scooter_id IN (?, ?, ?)", ours);
        jdbc.update("DELETE FROM telemetry_readings WHERE scooter_id IN (?, ?, ?)", ours);
        jdbc.update("DELETE FROM scooter_positions WHERE scooter_id IN (?, ?, ?)", ours);
        jdbc.update("DELETE FROM maintenance_tickets WHERE scooter_id IN (?, ?, ?)", ours);
        jdbc.update("DELETE FROM payments WHERE use_id IN (SELECT id FROM uses WHERE scooter_id IN (?, ?, ?))", ours);
        jdbc.update("DELETE FROM uses WHERE scooter_id IN (?, ?, ?)", ours);
        jdbc.update("UPDATE scooters SET status = 'AVAILABLE' WHERE id IN (?, ?, ?)", ours);
        jdbc.update("DELETE FROM accounts WHERE email = ?", OTHER_FRANCHISEE);
        if (filledHub != null) {
            jdbc.update("UPDATE hubs SET capacity = ? WHERE id = ?", filledHubCapacity, filledHub);
            filledHub = null;
        }
    }

    // --- the map ---

    @Test
    @Requirement("SCRUM-100")
    void franchiseeSeesEveryScooterOfTheFranchiseAtItsLastPosition() {
        reading("TR-005", GARAGEM_LATITUDE, GARAGEM_LONGITUDE, 12.0);

        MvcTestResult map = get("/api/v1/franchises/{id}/scooter-positions", franchise, tokens.franchisee());

        assertThat(map)
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying(
                        "$[?(@.scooterCode == 'TR-005')].latitude",
                        v -> assertThat(v).asArray().containsExactly(GARAGEM_LATITUDE))
                .hasPathSatisfying(
                        "$[?(@.scooterCode == 'TR-005')].hubName",
                        v -> assertThat(v).asArray().containsExactly("Hub Garagem Central"))
                .hasPathSatisfying(
                        "$[?(@.scooterCode == 'TR-005')].speedKmh",
                        v -> assertThat(v).asArray().containsExactly(12.0))
                .hasPathSatisfying(
                        "$[?(@.scooterCode == 'TR-001')].latitude",
                        v -> assertThat(v).asArray().containsExactly((Object) null));
        assertThat(get("/api/v1/franchises/{id}/scooter-positions", franchise, tokens.franchisor()))
                .hasStatus(HttpStatus.OK);
    }

    @Test
    @Requirement("SCRUM-100")
    void managerSeesOnlyTheScootersOfTheirResidence() {
        reading("TR-005", GARAGEM_LATITUDE, GARAGEM_LONGITUDE, 0.0);

        MvcTestResult map = get("/api/v1/subfleets/{id}/scooter-positions", acacias, tokens.manager());

        assertThat(map).hasStatus(HttpStatus.OK);
        assertThat(this.<List<String>>json(map, "$[*].scooterCode")).contains("TR-001", "TR-005");
        assertThat(get("/api/v1/subfleets/{id}/scooter-positions", jardim, tokens.manager()))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get("/api/v1/franchises/{id}/scooter-positions", franchise, tokens.manager()))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    @Requirement("SCRUM-100")
    void theMapIsNotForResidentsNorForAnotherFranchise() {
        String other = otherFranchisee();

        assertThat(get("/api/v1/franchises/{id}/scooter-positions", franchise, other)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get("/api/v1/subfleets/{id}/scooter-positions", acacias, other)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get("/api/v1/franchises/{id}/alerts", franchise, other)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get("/api/v1/franchises/{id}/scooter-positions", franchise, tokens.resident(TIAGO)))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get("/api/v1/subfleets/{id}/alerts", acacias, tokens.resident(TIAGO)))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    @Requirement("SCRUM-100")
    void anUnknownFranchiseOrResidenceIsNotFound() {
        assertThat(get("/api/v1/franchises/{id}/scooter-positions", 999_999L, tokens.franchisor()))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get("/api/v1/subfleets/{id}/alerts", 999_999L, tokens.franchisee()))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(post("/api/v1/alerts/{id}/recovery", 999_999L, tokens.franchisee()))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    // --- possible theft (BR10) ---

    @Test
    @Requirement("SCRUM-100")
    void aScooterAwayFromItsHubIsAPossibleTheftThatTheFranchiseeFollowsAndRecovers() {
        reading("TR-004", FAR_LATITUDE, FAR_LONGITUDE, 15.0);
        long alert = openAlertOf("TR-004", "THEFT");

        assertThat(get("/api/v1/franchises/{id}/alerts", franchise, tokens.franchisee()))
                .bodyJson()
                .hasPathSatisfying(
                        "$[?(@.id == %d)].scooterStatus".formatted(alert),
                        v -> assertThat(v).asArray().containsExactly("POSSIBLE_THEFT"))
                .hasPathSatisfying(
                        "$[?(@.id == %d)].latitude".formatted(alert),
                        v -> assertThat(v).asArray().containsExactly(FAR_LATITUDE));
        assertThat(get("/api/v1/alerts/{id}/route", alert, tokens.franchisee()))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$[*].latitude")
                .asArray()
                .containsExactly(FAR_LATITUDE);

        assertThat(post("/api/v1/alerts/{id}/recovery", alert, tokens.franchisee()))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.status")
                .isEqualTo("RECOVERED");
        assertThat(scooterStatus(tr004)).isEqualTo("AVAILABLE");
        assertThat(post("/api/v1/alerts/{id}/recovery", alert, tokens.franchisee()))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.rule")
                .isEqualTo("ALERT_CLOSED");
    }

    @Test
    @Requirement("SCRUM-100")
    void aStolenScooterThatIsNotFoundIsGivenUpAsLost() {
        reading("TR-004", FAR_LATITUDE, FAR_LONGITUDE, 15.0);
        long alert = openAlertOf("TR-004", "THEFT");

        assertThat(post("/api/v1/alerts/{id}/loss", alert, tokens.franchisee()))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.status")
                .isEqualTo("LOST");
        assertThat(scooterStatus(tr004)).isEqualTo("RETIRED");
    }

    /** BR12 and RGPD: the manager and the franchisor see the alert but do not act on it nor see the route. */
    @Test
    @Requirement("SCRUM-100")
    void managerAndFranchisorOnlyReadTheAlerts() {
        reading("TR-004", FAR_LATITUDE, FAR_LONGITUDE, 15.0);
        long alert = openAlertOf("TR-004", "THEFT");

        assertThat(this.<List<Integer>>json(
                        get("/api/v1/subfleets/{id}/alerts", acacias, tokens.manager()), "$[*].id"))
                .contains((int) alert);
        assertThat(get("/api/v1/franchises/{id}/alerts", franchise, tokens.franchisor())).hasStatus(HttpStatus.OK);
        for (String readOnly : List.of(tokens.manager(), tokens.franchisor(), otherFranchisee())) {
            assertThat(post("/api/v1/alerts/{id}/recovery", alert, readOnly)).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(post("/api/v1/alerts/{id}/loss", alert, readOnly)).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(get("/api/v1/alerts/{id}/route", alert, readOnly)).hasStatus(HttpStatus.FORBIDDEN);
        }
        assertThat(scooterStatus(tr004)).isEqualTo("POSSIBLE_THEFT");
    }

    @Test
    @Requirement("SCRUM-100")
    void closedAlertsAreListedByTheirStatus() {
        reading("TR-004", FAR_LATITUDE, FAR_LONGITUDE, 15.0);
        long alert = openAlertOf("TR-004", "THEFT");
        post("/api/v1/alerts/{id}/recovery", alert, tokens.franchisee());

        assertThat(this.<List<Integer>>json(
                        get("/api/v1/franchises/{id}/alerts", franchise, tokens.franchisee()), "$[*].id"))
                .doesNotContain((int) alert);
        assertThat(this.<List<Integer>>json(
                        get("/api/v1/franchises/{id}/alerts?status=RECOVERED", franchise, tokens.franchisee()),
                        "$[*].id"))
                .contains((int) alert);
    }

    // --- speeding (BR10, revised) ---

    @Test
    @Requirement("SCRUM-100")
    void aSpeedingAlertIsDismissedAndTheNextOneSendsTheScooterToMaintenance() {
        reading("TR-005", GARAGEM_LATITUDE, GARAGEM_LONGITUDE, 40.0);
        long first = openAlertOf("TR-005", "SPEEDING");

        assertThat(get("/api/v1/alerts/{id}/route", first, tokens.franchisee()))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.rule")
                .isEqualTo("ALERT_WRONG_KIND");
        assertThat(post("/api/v1/alerts/{id}/recovery", first, tokens.franchisee())).hasStatus(HttpStatus.CONFLICT);
        assertThat(post("/api/v1/alerts/{id}/dismissal", first, tokens.franchisee()))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.status")
                .isEqualTo("DISMISSED");

        clock.advanceSeconds(5);
        reading("TR-005", GARAGEM_LATITUDE, GARAGEM_LONGITUDE, 41.0);
        long second = openAlertOf("TR-005", "SPEEDING");
        assertThat(post("/api/v1/alerts/{id}/dismissal", second, tokens.manager())).hasStatus(HttpStatus.FORBIDDEN);

        MvcTestResult ticket = post("/api/v1/alerts/{id}/ticket", second, tokens.franchisee());
        assertThat(ticket).hasStatus(HttpStatus.CREATED);
        assertThat(ticket).bodyJson().extractingPath("$.description").asString().startsWith("Excesso de velocidade");
        assertThat(ticket.getResponse().getHeader(HttpHeaders.LOCATION))
                .matches(".*/api/v1/maintenance-tickets/\\d+$");
        assertThat(scooterStatus(tr005)).isEqualTo("MAINTENANCE");
    }

    // --- a scooter that is not returned (decided with Pedro) ---

    @Test
    @Requirement("SCRUM-100")
    void aScooterNotReturnedFor48HoursIsDeclaredLostAndItsLossFineWaivedWhenItComesBack() {
        long use = pickUp(tr001, 30); // expected back at 09:05
        clock.setLocal(2026, 11, 25, 9, 4);
        assertThat(this.<List<Integer>>json(overdue(franchise), "$[*].useId")).doesNotContain((int) use);
        assertThat(post("/api/v1/uses/{id}/loss", use, tokens.franchisee()))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.rule")
                .isEqualTo("USE_NOT_LOST_YET");

        clock.setLocal(2026, 11, 25, 9, 5);
        assertThat(overdue(franchise))
                .bodyJson()
                .hasPathSatisfying(
                        "$[?(@.useId == %d)].lateMinutes".formatted(use),
                        v -> assertThat(v).asArray().containsExactly(48 * 60))
                .hasPathSatisfying(
                        "$[?(@.useId == %d)].residentName".formatted(use),
                        v -> assertThat(v).asArray().containsExactly("Tiago Mendes"));
        assertThat(this.<List<Integer>>json(
                        get("/api/v1/subfleets/{id}/overdue-uses", acacias, tokens.manager()), "$[*].useId"))
                .contains((int) use);
        assertThat(post("/api/v1/uses/{id}/loss", use, tokens.manager())).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(post("/api/v1/uses/{id}/loss", use, tokens.resident(TIAGO))).hasStatus(HttpStatus.FORBIDDEN);

        assertThat(post("/api/v1/uses/{id}/loss", use, tokens.franchisee()))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.lossFineWaivableUntil")
                .isEqualTo("2026-12-09T09:05:00Z");
        assertThat(scooterStatus(tr001)).isEqualTo("RETIRED");
        assertThat(payment(use, "FINE")).isEqualTo("PAID 5000");
        assertThat(payment(use, "LOSS")).isEqualTo("PAID 30000");

        clock.setLocal(2026, 11, 28, 18, 0);
        assertThat(post("/api/v1/uses/{id}/loss-waiver", use, tokens.manager())).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(post("/api/v1/uses/{id}/loss-waiver", use, tokens.franchisee())).hasStatus(HttpStatus.OK);
        assertThat(payment(use, "LOSS")).isEqualTo("REFUNDED 30000");
        assertThat(scooterStatus(tr001)).isEqualTo("AVAILABLE");
        assertThat(this.<List<Integer>>json(overdue(franchise), "$[*].useId")).doesNotContain((int) use);
    }

    /** BR11: the answer says the scooter is in maintenance, and its ticket can then be closed (US13). */
    @Test
    @Requirement("SCRUM-101")
    void aLostScooterThatComesBackWithAnOpenTicketIsRepairedFirst() {
        long use = pickUp(tr001, 30); // expected back at 09:05
        telemetry.faultRaised("TR-001", "BRAKE_WEAR", "WARNING", null, clock.instant());
        long ticket = id("SELECT id FROM maintenance_tickets WHERE closed_at IS NULL AND scooter_id = " + tr001);
        clock.setLocal(2026, 11, 25, 9, 5);
        assertThat(post("/api/v1/uses/{id}/loss", use, tokens.franchisee())).hasStatus(HttpStatus.OK);

        assertThat(post("/api/v1/uses/{id}/loss-waiver", use, tokens.franchisee()))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.scooterStatus")
                .isEqualTo("MAINTENANCE");
        assertThat(post("/api/v1/maintenance-tickets/{id}/close", ticket, tokens.franchisee()))
                .hasStatus(HttpStatus.OK);
        assertThat(scooterStatus(tr001)).isEqualTo("AVAILABLE");
    }

    /** A loss fine the resident could not pay stays owed; if the scooter comes back, the debt is waived. */
    @Test
    @Requirement("SCRUM-100")
    void aLostScooterWhoseLossFineWasDeclinedComesBackWithTheDebtWaived() {
        long use = pickUp(tr001, 30); // expected back at 09:05
        clock.setLocal(2026, 11, 25, 9, 5);
        assertThat(post("/api/v1/uses/{id}/loss", use, tokens.franchisee())).hasStatus(HttpStatus.OK);
        jdbc.update("UPDATE payments SET status = 'DECLINED' WHERE use_id = ? AND kind = 'LOSS'", use);

        clock.setLocal(2026, 11, 26, 10, 0);
        assertThat(this.<List<Integer>>json(overdue(franchise), "$[*].useId")).contains((int) use);
        assertThat(post("/api/v1/uses/{id}/loss-waiver", use, tokens.franchisee())).hasStatus(HttpStatus.OK);
        assertThat(payment(use, "LOSS")).isEqualTo("WAIVED 30000");
        assertThat(scooterStatus(tr001)).isEqualTo("AVAILABLE");
        assertThat(this.<List<Integer>>json(overdue(franchise), "$[*].useId")).doesNotContain((int) use);
    }

    /**
     * SCRUM-1019: a replacement took the lost scooter's place, so its hub is full. The loss fine is still
     * refunded (the 14 days do not wait for a place) and the scooter stays retired until there is one.
     */
    @Test
    @Requirement("SCRUM-100")
    void aLossFineIsWaivedEvenWhenTheHubIsFull() {
        long use = pickUp(tr001, 30); // expected back at 09:05
        clock.setLocal(2026, 11, 25, 9, 5);
        assertThat(post("/api/v1/uses/{id}/loss", use, tokens.franchisee())).hasStatus(HttpStatus.OK);
        fillTheHubOf(tr001);

        clock.setLocal(2026, 11, 26, 10, 0);
        assertThat(post("/api/v1/uses/{id}/loss-waiver", use, tokens.franchisee()))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.scooterStatus")
                .isEqualTo("RETIRED");
        assertThat(payment(use, "LOSS")).isEqualTo("REFUNDED 30000");
        assertThat(scooterStatus(tr001)).isEqualTo("RETIRED");
        // It stays in the list, waiting to be put back, also after the 14 days of the waiver.
        clock.setLocal(2026, 12, 10, 10, 0);
        assertThat(overdue(franchise))
                .bodyJson()
                .hasPathSatisfying(
                        "$[?(@.useId == %d)].lossFineWaived".formatted(use),
                        v -> assertThat(v).asArray().containsExactly(true));

        // «Pôr de volta no hub»: refused while the hub is full, done once a place is free.
        assertThat(post("/api/v1/uses/{id}/lost-scooter-return", use, tokens.franchisee()))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.rule")
                .isEqualTo("HUB_FULL");
        assertThat(post("/api/v1/uses/{id}/lost-scooter-return", use, tokens.manager()))
                .hasStatus(HttpStatus.FORBIDDEN);
        jdbc.update("UPDATE hubs SET capacity = capacity + 1 WHERE id = ?", filledHub);
        assertThat(post("/api/v1/uses/{id}/lost-scooter-return", use, tokens.franchisee()))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.scooterStatus")
                .isEqualTo("AVAILABLE");
        assertThat(scooterStatus(tr001)).isEqualTo("AVAILABLE");
        assertThat(this.<List<Integer>>json(overdue(franchise), "$[*].useId")).doesNotContain((int) use);
    }

    // --- helpers ---

    /** Every place of the scooter's hub is taken by the other scooters (a retired one takes none). */
    private void fillTheHubOf(long scooterId) {
        filledHub = jdbc.queryForObject("SELECT hub_id FROM scooters WHERE id = ?", Long.class, scooterId);
        filledHubCapacity = jdbc.queryForObject("SELECT capacity FROM hubs WHERE id = ?", Integer.class, filledHub);
        jdbc.update(
                "UPDATE hubs SET capacity = (SELECT count(*) FROM scooters WHERE hub_id = ? AND status <> 'RETIRED')"
                        + " WHERE id = ?",
                filledHub,
                filledHub);
    }

    private void reading(String code, double latitude, double longitude, double speedKmh) {
        assertThat(telemetry.record(code, clock.instant(), latitude, longitude, speedKmh)).isTrue();
    }

    private long openAlertOf(String code, String kind) {
        List<Integer> ids = json(
                get("/api/v1/franchises/{id}/alerts", franchise, tokens.franchisee()),
                "$[?(@.scooterCode == '%s' && @.kind == '%s')].id".formatted(code, kind));
        assertThat(ids).hasSize(1);
        return ids.get(0);
    }

    private long pickUp(long scooterId, int minutes) {
        MvcTestResult started = mvc.post()
                .uri("/api/v1/uses")
                .header(HttpHeaders.AUTHORIZATION, tokens.resident(TIAGO))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"scooterId\": %d, \"durationMinutes\": %d}".formatted(scooterId, minutes))
                .exchange();
        assertThat(started).hasStatus(HttpStatus.CREATED);
        return this.<Integer>json(started, "$.id");
    }

    private MvcTestResult overdue(long franchiseId) {
        return get("/api/v1/franchises/{id}/overdue-uses", franchiseId, tokens.franchisee());
    }

    private String otherFranchisee() {
        long portoSereno = id("SELECT id FROM franchises WHERE city = 'Porto Sereno'");
        return tokens.forAccount(accounts.save(Account.invitedFranchisee(portoSereno, OTHER_FRANCHISEE, clock.instant())));
    }

    private MvcTestResult get(String uri, long id, String authorization) {
        return mvc.get().uri(uri, id).header(HttpHeaders.AUTHORIZATION, authorization).exchange();
    }

    private MvcTestResult post(String uri, long id, String authorization) {
        return mvc.post().uri(uri, id).header(HttpHeaders.AUTHORIZATION, authorization).exchange();
    }

    private String scooterStatus(long scooterId) {
        return jdbc.queryForObject("SELECT status FROM scooters WHERE id = ?", String.class, scooterId);
    }

    private String payment(long useId, String kind) {
        return jdbc.queryForObject(
                "SELECT status || ' ' || amount_cents FROM payments WHERE use_id = ? AND kind = ?",
                String.class,
                useId,
                kind);
    }

    private <T> T json(MvcTestResult result, String path) {
        try {
            return JsonPath.read(result.getResponse().getContentAsString(), path);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private long id(String sql) {
        Long id = jdbc.queryForObject(sql, Long.class);
        assertThat(id).isNotNull();
        return id;
    }
}
