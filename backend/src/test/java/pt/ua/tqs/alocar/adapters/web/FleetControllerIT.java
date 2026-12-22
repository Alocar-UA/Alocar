package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.TestTokens;
import pt.ua.tqs.alocar.TestcontainersConfiguration;
import pt.ua.tqs.alocar.application.BusinessRuleException;
import pt.ua.tqs.alocar.application.DockingService;
import pt.ua.tqs.alocar.application.FleetService;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;

/**
 * US11 through HTTP, service, JPA and Flyway on a real PostgreSQL, using the seeded franchises (Vale
 * da Ria with Quinta das Acácias and Jardim do Rio; Porto Sereno with Farol Azul). The hubs these
 * tests register start with a common prefix and are removed afterwards, with their scooters. BR12:
 * requests are made by the franchisee of the franchise (the demonstration one for Vale da Ria, an
 * account created here for Porto Sereno) or, for reading other franchises, by the franchisor.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class, TestTokens.class})
class FleetControllerIT {

    private static final String PREFIX = "Hub teste US11";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private DockingService docking;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TestTokens tokens;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private FleetService fleetService;

    private Account portoSerenoFranchisee;

    private long valeDaRia;
    private long portoSereno;
    private long quinta;
    private long jardim;
    private long farol;

    @BeforeEach
    void setUp() {
        clock.setLocal(2026, 11, 30, 10, 0);
        valeDaRia = id("SELECT id FROM franchises WHERE city = 'Vale da Ria'");
        portoSereno = id("SELECT id FROM franchises WHERE city = 'Porto Sereno'");
        quinta = id("SELECT id FROM subfleets WHERE name = 'Residencial Quinta das Acácias'");
        jardim = id("SELECT id FROM subfleets WHERE name = 'Condomínio Jardim do Rio'");
        farol = id("SELECT id FROM subfleets WHERE name = 'Residência Farol Azul'");
        portoSerenoFranchisee = accounts.save(
                Account.invitedFranchisee(portoSereno, "franqueado.us11." + UUID.randomUUID() + "@teste.exemplo.pt", Instant.now()));
    }

    @AfterEach
    void cleanUp() {
        String testHubs = "SELECT id FROM hubs WHERE name ILIKE '" + PREFIX + "%'";
        jdbc.update("DELETE FROM scooter_transfers WHERE from_hub_id IN (" + testHubs + ") OR to_hub_id IN ("
                + testHubs + ")");
        jdbc.update("DELETE FROM scooters WHERE hub_id IN (" + testHubs + ")");
        jdbc.update("DELETE FROM hubs WHERE name ILIKE ?", PREFIX + "%");
        accounts.delete(portoSerenoFranchisee);
    }

    @Test
    @Requirement("SCRUM-99")
    void franchisesAreListedByCity() {
        assertThat(mvc.get().uri("/api/v1/franchises").header(HttpHeaders.AUTHORIZATION, tokens.franchisor()))
                .hasStatus(200)
                .bodyJson()
                .extractingPath("$[*].city")
                .asArray()
                .contains("Porto Sereno", "Vale da Ria");
    }

    @Test
    @Requirement("SCRUM-99")
    void registeredHubIsAlwaysOpenAndListedInItsSubfleetAndFranchise() {
        MvcTestResult result = registerHub(jardim, PREFIX + " Jardim", 6);

        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.subfleetName").isEqualTo("Condomínio Jardim do Rio");
        assertThat(result).bodyJson().extractingPath("$.capacity").asNumber().isEqualTo(6);
        assertThat(result).bodyJson().extractingPath("$.openingTime").isNull();
        assertThat(result).bodyJson().extractingPath("$.openDays").asArray().hasSize(7);
        assertThat(result).bodyJson().extractingPath("$.scooters").asArray().isEmpty();

        assertThat(asFranchisee("/api/v1/subfleets/{id}/hubs", jardim))
                .hasStatus(200)
                .bodyJson()
                .extractingPath("$[*].name")
                .asArray()
                .containsExactly(PREFIX + " Jardim");
        assertThat(asFranchisee("/api/v1/franchises/{id}/hubs", valeDaRia))
                .hasStatus(200)
                .bodyJson()
                .extractingPath("$[*].name")
                .asArray()
                .contains("Hub Bloco A", "Hub Bloco B", "Hub Garagem Central", PREFIX + " Jardim");
        assertThat(mvc.get()
                        .uri("/api/v1/franchises/{id}/hubs", portoSereno)
                        .header(HttpHeaders.AUTHORIZATION, tokens.franchisor()))
                .bodyJson()
                .extractingPath("$[*].name")
                .asArray()
                .doesNotContain(PREFIX + " Jardim");
    }

    @Test
    @Requirement("SCRUM-99")
    void hubNameIsUniqueWithinTheFranchiseOnly() {
        assertThat(registerHub(jardim, PREFIX + " Central", 4)).hasStatus(201);

        MvcTestResult sameFranchise = registerHub(jardim, PREFIX + " Central", 4);
        assertThat(sameFranchise).hasStatus(409);
        assertThat(sameFranchise).bodyJson().extractingPath("$.rule").isEqualTo("HUB_NAME_TAKEN");

        MvcTestResult otherCase = registerHub(jardim, (PREFIX + " Central").toUpperCase(), 4);
        assertThat(otherCase).hasStatus(409);
        assertThat(otherCase).bodyJson().extractingPath("$.rule").isEqualTo("HUB_NAME_TAKEN");

        assertThat(registerHub(farol, PREFIX + " Central", 4)).hasStatus(201);
    }

    @Test
    @Requirement("SCRUM-99")
    void seededHubNameCannotBeRepeatedInTheSameCity() {
        MvcTestResult result = mvc.post()
                .uri("/api/v1/subfleets/{id}/hubs", jardim)
                .header(HttpHeaders.AUTHORIZATION, tokens.franchisee())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Hub Bloco A\", \"block\": \"A\", \"capacity\": 4}")
                .exchange();

        assertThat(result).hasStatus(409);
    }

    @Test
    @Requirement("SCRUM-99")
    void invalidHubsAreRefused() {
        MvcTestResult negative = registerHub(jardim, PREFIX + " Negativo", -1);
        assertThat(negative).hasStatus(400);
        assertThat(negative).bodyJson().extractingPath("$.detail").asString().contains("capacidade");

        MvcTestResult tooBig = registerHub(jardim, PREFIX + " Enorme", 51);
        assertThat(tooBig).hasStatus(400);
        assertThat(tooBig).bodyJson().extractingPath("$.detail").asString().contains("50");
        assertThat(registerHub(jardim, PREFIX + " Grande", 50)).hasStatus(201);

        assertThat(mvc.post()
                        .uri("/api/v1/subfleets/{id}/hubs", jardim)
                        .header(HttpHeaders.AUTHORIZATION, tokens.franchisee())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \" \", \"block\": \"A\", \"capacity\": 4}"))
                .hasStatus(400);
        assertThat(registerHub(999_999L, PREFIX + " Perdido", 4)).hasStatus(404);
    }

    /** US12: a hub registered with its place is shown on the map; both coordinates or none. */
    @Test
    @Requirement({"SCRUM-99", "SCRUM-100"})
    void aHubIsRegisteredWithItsPlaceOnTheMap() {
        MvcTestResult placed = registerHubAt(jardim, PREFIX + " Mapa", "\"latitude\": 40.6331, \"longitude\": -8.6555");
        assertThat(placed).hasStatus(201);
        assertThat(placed).bodyJson().extractingPath("$.latitude").asNumber().isEqualTo(40.6331);
        assertThat(placed).bodyJson().extractingPath("$.longitude").asNumber().isEqualTo(-8.6555);
        assertThat(registerHub(jardim, PREFIX + " Sem mapa", 4))
                .bodyJson()
                .extractingPath("$.latitude")
                .isNull();

        assertThat(registerHubAt(jardim, PREFIX + " Meio", "\"latitude\": 40.6331")).hasStatus(400);
        assertThat(registerHubAt(jardim, PREFIX + " Fora", "\"latitude\": 91, \"longitude\": -8.6555"))
                .hasStatus(400);
        assertThat(registerHubAt(jardim, PREFIX + " Fora", "\"latitude\": 40.6, \"longitude\": -181"))
                .hasStatus(400);
    }

    /** US12: the hubs of the seeded residence are on the map (V17). */
    @Test
    @Requirement("SCRUM-100")
    void theHubListShowsWhereEachHubIs() {
        assertThat(mvc.get().uri("/api/v1/hubs").header(HttpHeaders.AUTHORIZATION, tokens.manager()))
                .hasStatus(200)
                .bodyJson()
                .hasPathSatisfying(
                        "$[?(@.name == 'Hub Bloco A')].latitude", v -> assertThat(v).asArray().containsExactly(40.631))
                .hasPathSatisfying(
                        "$[?(@.name == 'Hub Bloco A')].longitude", v -> assertThat(v).asArray().containsExactly(-8.659));
    }

    @Test
    @Requirement("SCRUM-99")
    void newScooterIsAvailableWithAGeneratedCodeUntilTheHubIsFull() {
        long hub = hubId(registerHub(jardim, PREFIX + " Pequeno", 2));

        MvcTestResult first = addScooter(hub);
        MvcTestResult second = addScooter(hub);
        MvcTestResult third = addScooter(hub);

        assertThat(first).hasStatus(201);
        assertThat(first).bodyJson().extractingPath("$.status").isEqualTo("AVAILABLE");
        assertThat(first).bodyJson().extractingPath("$.hubId").asNumber().isEqualTo((int) hub);
        assertThat(this.<String>json(first, "$.code")).matches("TR-\\d{3,}");
        assertThat(second).hasStatus(201);
        assertThat(this.<String>json(second, "$.code")).isNotEqualTo(json(first, "$.code"));
        assertThat(third).hasStatus(409);
        assertThat(third).bodyJson().extractingPath("$.rule").isEqualTo("HUB_FULL");
        assertThat(addScooter(999_999L)).hasStatus(404);
    }

    @Test
    @Requirement("SCRUM-100")
    void aRetiredScooterNoLongerTakesAPlaceAtItsHub() {
        long hub = hubId(registerHub(jardim, PREFIX + " Roubada", 1));
        long stolen = scooterId(addScooter(hub));
        long from = hubId(registerHub(jardim, PREFIX + " Origem", 4));
        long scooter = scooterId(addScooter(from));
        // US12: the scooter was declared lost (stolen or never returned) and left the fleet.
        jdbc.update("UPDATE scooters SET status = 'RETIRED' WHERE id = ?", stolen);

        assertThat(transfer(scooter, hub)).hasStatus(201);
        jdbc.update("UPDATE scooters SET status = 'RETIRED' WHERE id = ?", scooter);
        assertThat(addScooter(hub)).hasStatus(201);
    }

    @Test
    @Requirement("SCRUM-99")
    void br1ScooterMovesToAnotherSubfleetOfTheCityAndTheTransferIsKept() {
        long from = hubId(registerHub(jardim, PREFIX + " Origem", 4));
        long to = hubId(registerHub(quinta, PREFIX + " Quinta", 4));
        long scooter = scooterId(addScooter(from));

        MvcTestResult result = transfer(scooter, to);

        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.fromHubName").isEqualTo(PREFIX + " Origem");
        assertThat(result).bodyJson().extractingPath("$.toHubName").isEqualTo(PREFIX + " Quinta");
        assertThat(result).bodyJson().extractingPath("$.transferredAt").isEqualTo("2026-11-30T10:00:00Z");
        assertThat(jdbc.queryForObject("SELECT hub_id FROM scooters WHERE id = ?", Long.class, scooter))
                .isEqualTo(to);
        assertThat(asFranchisee("/api/v1/scooters/{id}/transfers", scooter))
                .hasStatus(200)
                .bodyJson()
                .extractingPath("$[*].toHubName")
                .asArray()
                .containsExactly(PREFIX + " Quinta");
        assertThat(asFranchisee("/api/v1/subfleets/{id}/hubs", quinta))
                .bodyJson()
                .extractingPath("$[?(@.name == '" + PREFIX + " Quinta')].scooters[*].id")
                .asArray()
                .containsExactly((int) scooter);
    }

    /** US04: until it says it is locked at the new hub, nobody may think it must go back to the old one. */
    @Test
    @Requirement({"SCRUM-92", "SCRUM-99"})
    void aTransferredScooterForgetsTheHubItWasLockedAt() {
        long from = hubId(registerHub(jardim, PREFIX + " Origem", 4));
        long to = hubId(registerHub(quinta, PREFIX + " Quinta", 4));
        long scooter = scooterId(addScooter(from));
        jdbc.update("UPDATE scooters SET docked_at = 'hub-antigo' WHERE id = ?", scooter);

        assertThat(transfer(scooter, to)).hasStatus(201);

        assertThat(jdbc.queryForObject("SELECT docked_at FROM scooters WHERE id = ?", String.class, scooter))
                .isNull();
    }

    /** The simulator hears of the transfer a moment later, so a last reading may still name the old hub. */
    @Test
    @Requirement({"SCRUM-92", "SCRUM-99"})
    void aLateReadingFromTheOldHubIsNotTakenForTheNewOne() {
        long from = hubId(registerHub(jardim, PREFIX + " Origem", 4));
        long to = hubId(registerHub(quinta, PREFIX + " Quinta", 4));
        long scooter = scooterId(addScooter(from));
        String code = jdbc.queryForObject("SELECT code FROM scooters WHERE id = ?", String.class, scooter);
        docking.onReading(code, Instant.parse("2026-11-30T09:59:55Z"), true, "hub-antigo");
        assertThat(transfer(scooter, to)).hasStatus(201);

        docking.onReading(code, Instant.parse("2026-11-30T10:00:00Z"), true, "hub-antigo");
        assertThat(dockOf(scooter)).isNull();

        docking.onReading(code, Instant.parse("2026-11-30T10:00:05Z"), true, "hub-novo");
        assertThat(dockOf(scooter)).isEqualTo("hub-novo");

        // Taken back to the old hub, without a transfer, it says so again.
        docking.onReading(code, Instant.parse("2026-11-30T10:00:10Z"), true, "hub-antigo");
        assertThat(dockOf(scooter)).isEqualTo("hub-antigo");
    }

    /** Transferred in the app but still at the old hub: once it is unlocked, a lock there counts again. */
    @Test
    @Requirement({"SCRUM-92", "SCRUM-99"})
    void onceUnlockedATransferredScooterMayBeLockedAtTheOldHub() {
        long from = hubId(registerHub(jardim, PREFIX + " Origem", 4));
        long to = hubId(registerHub(quinta, PREFIX + " Quinta", 4));
        long scooter = scooterId(addScooter(from));
        String code = jdbc.queryForObject("SELECT code FROM scooters WHERE id = ?", String.class, scooter);
        docking.onReading(code, Instant.parse("2026-11-30T09:59:55Z"), true, "hub-antigo");
        assertThat(transfer(scooter, to)).hasStatus(201);

        docking.onReading(code, Instant.parse("2026-11-30T10:00:00Z"), false, null);
        docking.onReading(code, Instant.parse("2026-11-30T10:00:05Z"), true, "hub-antigo");

        assertThat(dockOf(scooter)).isEqualTo("hub-antigo");
    }

    private String dockOf(long scooter) {
        return jdbc.queryForObject("SELECT docked_at FROM scooters WHERE id = ?", String.class, scooter);
    }

    @Test
    @Requirement("SCRUM-99")
    void transfersAreRefusedForAnotherCityAScooterNotAvailableTheSameHubOrAFullHub() {
        long from = hubId(registerHub(jardim, PREFIX + " Origem", 4));
        long otherCity = hubId(registerHub(farol, PREFIX + " Farol", 4));
        long full = hubId(registerHub(jardim, PREFIX + " Cheio", 1));
        long scooter = scooterId(addScooter(from));
        addScooter(full);

        // BR12 refuses a target hub of another franchise (403) before BR1 is checked; the service still
        // refuses it with BR1 for any caller that reaches it.
        assertThat(transfer(scooter, otherCity)).hasStatus(403);
        assertThatThrownBy(() -> fleetService.transfer(scooter, otherCity))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("rule")
                .isEqualTo("BR1");
        assertRefused(transfer(scooter, from), "SAME_HUB");
        assertRefused(transfer(scooter, full), "HUB_FULL");
        jdbc.update("UPDATE scooters SET status = 'MAINTENANCE' WHERE id = ?", scooter);
        long target = hubId(registerHub(jardim, PREFIX + " Destino", 4));
        assertRefused(transfer(scooter, target), "SCOOTER_NOT_AVAILABLE");

        assertThat(jdbc.queryForObject("SELECT hub_id FROM scooters WHERE id = ?", Long.class, scooter))
                .isEqualTo(from);
        assertThat(asFranchisee("/api/v1/scooters/{id}/transfers", scooter))
                .bodyJson()
                .extractingPath("$")
                .asArray()
                .isEmpty();
        assertThat(transfer(999_999L, target)).hasStatus(404);
        assertThat(transfer(scooter, 999_999L)).hasStatus(404);
        assertThat(asFranchisee("/api/v1/scooters/{id}/transfers", 999_999L)).hasStatus(404);
    }

    /** Two transfers race for the last place of a hub: the hub row is locked, so only one gets it. */
    @Test
    @Requirement("SCRUM-99")
    void twoTransfersRacingForTheLastPlaceOnlyOneWins() throws Exception {
        long from = hubId(registerHub(jardim, PREFIX + " Origem", 4));
        long target = hubId(registerHub(jardim, PREFIX + " Ultimo lugar", 1));
        long first = scooterId(addScooter(from));
        long second = scooterId(addScooter(from));

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> moveFirst = () -> {
                start.await();
                return transfer(first, target).getResponse().getStatus();
            };
            Callable<Integer> moveSecond = () -> {
                start.await();
                return transfer(second, target).getResponse().getStatus();
            };
            Future<Integer> a = pool.submit(moveFirst);
            Future<Integer> b = pool.submit(moveSecond);
            start.countDown();

            assertThat(List.of(a.get(), b.get())).containsExactlyInAnyOrder(201, 409);
        } finally {
            pool.shutdown();
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM scooters WHERE hub_id = ?", Long.class, target))
                .isEqualTo(1);
    }

    private MvcTestResult registerHub(long subfleetId, String name, int capacity) {
        return mvc.post()
                .uri("/api/v1/subfleets/{id}/hubs", subfleetId)
                .header(HttpHeaders.AUTHORIZATION, subfleetId == farol
                        ? tokens.forAccount(portoSerenoFranchisee)
                        : tokens.franchisee())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"%s\", \"block\": \"Entrada\", \"capacity\": %d}".formatted(name, capacity))
                .exchange();
    }

    /** BR12: a read by the franchisee of Vale da Ria. */
    private MockMvcTester.MockMvcRequestBuilder asFranchisee(String uri, Object id) {
        return mvc.get().uri(uri, id).header(HttpHeaders.AUTHORIZATION, tokens.franchisee());
    }

    private MvcTestResult registerHubAt(long subfleetId, String name, String place) {
        return mvc.post()
                .uri("/api/v1/subfleets/{id}/hubs", subfleetId)
                .header(HttpHeaders.AUTHORIZATION, tokens.franchisee())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"%s\", \"block\": \"Entrada\", \"capacity\": 4, %s}".formatted(name, place))
                .exchange();
    }

    private MvcTestResult addScooter(long hubId) {
        return mvc.post()
                .uri("/api/v1/hubs/{id}/scooters", hubId)
                .header(HttpHeaders.AUTHORIZATION, tokens.franchisee())
                .exchange();
    }

    private MvcTestResult transfer(long scooterId, long hubId) {
        return mvc.post()
                .uri("/api/v1/scooters/{id}/transfers", scooterId)
                .header(HttpHeaders.AUTHORIZATION, tokens.franchisee())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"hubId\": " + hubId + "}")
                .exchange();
    }

    private void assertRefused(MvcTestResult result, String rule) {
        assertThat(result).hasStatus(409);
        assertThat(result).bodyJson().extractingPath("$.rule").isEqualTo(rule);
    }

    private long hubId(MvcTestResult result) {
        assertThat(result).hasStatus(201);
        return this.<Number>json(result, "$.id").longValue();
    }

    private long scooterId(MvcTestResult result) {
        assertThat(result).hasStatus(201);
        return this.<Number>json(result, "$.id").longValue();
    }

    private <T> T json(MvcTestResult result, String path) {
        try {
            return JsonPath.read(result.getResponse().getContentAsString(), path);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private long id(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        assertThat(value).isNotNull();
        return value;
    }
}
