package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.TestTokens;
import pt.ua.tqs.alocar.TestcontainersConfiguration;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/**
 * BR12 for the franchisee (US10, US11, US14): franchises, subfleets, join links, fleet and tariff are
 * managed only by the franchisee of their franchise; the franchisor only reads them and the manager
 * only reads their own subfleet. The hubs of «Quinta das Acácias», «Jardim do Rio» (Vale da Ria) and
 * «Farol Azul» (Porto Sereno), and a scooter, are created here with a unique suffix and removed
 * afterwards, with the subfleets the tests create.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class, TestTokens.class})
class FranchiseeAccessIT {

    private static final String TEST_SUBFLEET = "Residência de teste BR12";

    private static final String TEST_HUB = "Hub teste BR12";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestTokens tokens;

    @Autowired
    private HubRepository hubs;

    @Autowired
    private ScooterRepository scooters;

    @Autowired
    private SubfleetRepository subfleets;

    private long valeDaRia;
    private long portoSereno;
    private long acacias;
    private long jardim;
    private long farol;
    private Hub acaciasHub;
    private Hub jardimHub;
    private Hub farolHub;
    private Scooter scooter;

    @BeforeEach
    void setUp() {
        valeDaRia = id("SELECT id FROM franchises WHERE city = 'Vale da Ria'");
        portoSereno = id("SELECT id FROM franchises WHERE city = 'Porto Sereno'");
        acacias = id("SELECT id FROM subfleets WHERE name = 'Residencial Quinta das Acácias'");
        jardim = id("SELECT id FROM subfleets WHERE name = 'Condomínio Jardim do Rio'");
        farol = id("SELECT id FROM subfleets WHERE name = 'Residência Farol Azul'");
        String suffix = " " + UUID.randomUUID();
        acaciasHub = hubs.save(new Hub(TEST_HUB + " Acácias" + suffix, "-", 5, subfleet(acacias), null, null));
        jardimHub = hubs.save(new Hub(TEST_HUB + " Jardim" + suffix, "-", 5, subfleet(jardim), null, null));
        farolHub = hubs.save(new Hub(TEST_HUB + " Farol" + suffix, "-", 5, subfleet(farol), null, null));
        scooter = scooters.save(new Scooter(
                "BR12-" + UUID.randomUUID().toString().substring(0, 8), acaciasHub, ScooterStatus.AVAILABLE));
    }

    @AfterEach
    void cleanUp() {
        String testHubs = "SELECT id FROM hubs WHERE name LIKE '" + TEST_HUB + "%'";
        jdbc.update("DELETE FROM scooter_transfers WHERE from_hub_id IN (" + testHubs + ") OR to_hub_id IN ("
                + testHubs + ")");
        jdbc.update("DELETE FROM scooters WHERE hub_id IN (" + testHubs + ")");
        jdbc.update("DELETE FROM hubs WHERE name LIKE ?", TEST_HUB + "%");
        jdbc.update("DELETE FROM subfleets WHERE name LIKE ?", TEST_SUBFLEET + "%");
    }

    @Test
    @Requirement("SCRUM-361")
    void franchiseeListsOnlyTheirFranchise() {
        assertThat(call(mvc.get().uri("/api/v1/franchises"), tokens.franchisee()))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$[*].city")
                .asArray()
                .containsExactly("Vale da Ria");
    }

    @Test
    @Requirement("SCRUM-361")
    void franchisorListsAllFranchisesAndOtherRolesCannot() {
        assertThat(call(mvc.get().uri("/api/v1/franchises"), tokens.franchisor()))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$[*].city")
                .asArray()
                .contains("Porto Sereno", "Vale da Ria");
        assertThat(call(mvc.get().uri("/api/v1/franchises"), tokens.manager())).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(call(mvc.get().uri("/api/v1/franchises"), residentToken())).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    @Requirement("SCRUM-361")
    void franchiseeCannotCreateASubfleetInAnotherFranchise() {
        assertThat(createSubfleet(portoSereno, TEST_SUBFLEET, tokens.franchisee())).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM subfleets WHERE name = ?", Integer.class, TEST_SUBFLEET))
                .isZero();
    }

    @Test
    @Requirement("SCRUM-361")
    void franchiseeCannotChangeTheTariffOfAnotherFranchise() {
        Map<String, Object> before = tariffOf(portoSereno);

        assertThat(defineTariff(portoSereno, tokens.franchisee())).hasStatus(HttpStatus.FORBIDDEN);

        assertThat(tariffOf(portoSereno)).isEqualTo(before);
    }

    @Test
    @Requirement("SCRUM-361")
    void franchiseeCannotManageTheJoinLinkOfAnotherFranchisesSubfleet() {
        String token = jdbc.queryForObject("SELECT join_token FROM subfleets WHERE id = ?", String.class, farol);

        assertThat(call(mvc.post().uri("/api/v1/subfleets/{id}/join-link", farol), tokens.franchisee()))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(call(mvc.delete().uri("/api/v1/subfleets/{id}/join-link", farol), tokens.franchisee()))
                .hasStatus(HttpStatus.FORBIDDEN);

        assertThat(jdbc.queryForMap("SELECT join_token, join_link_active FROM subfleets WHERE id = ?", farol))
                .containsEntry("join_token", token)
                .containsEntry("join_link_active", true);
    }

    @Test
    @Requirement("SCRUM-361")
    void franchiseeCannotReadOrChangeTheFleetOfAnotherFranchise() {
        String franchisee = tokens.franchisee();

        assertThat(call(mvc.get().uri("/api/v1/franchises/{id}/subfleets", portoSereno), franchisee))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(call(mvc.get().uri("/api/v1/franchises/{id}/hubs", portoSereno), franchisee))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(call(mvc.get().uri("/api/v1/franchises/{id}/tariff", portoSereno), franchisee))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(call(mvc.get().uri("/api/v1/subfleets/{id}", farol), franchisee)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(call(mvc.get().uri("/api/v1/subfleets/{id}/hubs", farol), franchisee))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(registerHub(farol, franchisee)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(addScooter(farolHub.getId(), franchisee)).hasStatus(HttpStatus.FORBIDDEN);
    }

    /** Review focus 5: the franchisee moves scooters only within their franchise (origin and target). */
    @Test
    @Requirement("SCRUM-361")
    void franchiseeCannotTransferAScooterToAHubOfAnotherFranchise() {
        assertThat(transfer(scooter.getId(), farolHub.getId(), tokens.franchisee())).hasStatus(HttpStatus.FORBIDDEN);

        assertThat(jdbc.queryForObject("SELECT hub_id FROM scooters WHERE id = ?", Long.class, scooter.getId()))
                .isEqualTo(acaciasHub.getId());
    }

    /** The origin side of the same rule: another franchise's scooter cannot be moved into one's own hub. */
    @Test
    @Requirement("SCRUM-361")
    void franchiseeCannotTransferAScooterOfAnotherFranchiseIntoTheirHub() {
        Scooter farolScooter = scooters.save(new Scooter(
                "BR12-" + UUID.randomUUID().toString().substring(0, 8), farolHub, ScooterStatus.AVAILABLE));

        assertThat(transfer(farolScooter.getId(), jardimHub.getId(), tokens.franchisee()))
                .hasStatus(HttpStatus.FORBIDDEN);

        assertThat(jdbc.queryForObject("SELECT hub_id FROM scooters WHERE id = ?", Long.class, farolScooter.getId()))
                .isEqualTo(farolHub.getId());
    }

    @Test
    @Requirement("SCRUM-361")
    void franchiseeManagesTheirOwnFranchise() {
        String franchisee = tokens.franchisee();

        MvcTestResult created = createSubfleet(valeDaRia, TEST_SUBFLEET, franchisee);
        assertThat(created).hasStatus(HttpStatus.CREATED);
        long subfleet = this.<Number>json(created, "$.id").longValue();
        assertThat(call(mvc.get().uri("/api/v1/franchises/{id}/subfleets", valeDaRia), franchisee))
                .hasStatus(HttpStatus.OK);
        assertThat(call(mvc.get().uri("/api/v1/subfleets/{id}", subfleet), franchisee)).hasStatus(HttpStatus.OK);
        assertThat(call(mvc.post().uri("/api/v1/subfleets/{id}/join-link", subfleet), franchisee))
                .hasStatus(HttpStatus.OK);
        assertThat(call(mvc.delete().uri("/api/v1/subfleets/{id}/join-link", subfleet), franchisee))
                .hasStatus(HttpStatus.NO_CONTENT);

        assertThat(registerHub(jardim, franchisee)).hasStatus(HttpStatus.CREATED);
        assertThat(call(mvc.get().uri("/api/v1/subfleets/{id}/hubs", jardim), franchisee)).hasStatus(HttpStatus.OK);
        assertThat(call(mvc.get().uri("/api/v1/franchises/{id}/hubs", valeDaRia), franchisee))
                .hasStatus(HttpStatus.OK);
        assertThat(addScooter(jardimHub.getId(), franchisee)).hasStatus(HttpStatus.CREATED);
        assertThat(transfer(scooter.getId(), jardimHub.getId(), franchisee)).hasStatus(HttpStatus.CREATED);
        assertThat(call(mvc.get().uri("/api/v1/scooters/{id}/transfers", scooter.getId()), franchisee))
                .hasStatus(HttpStatus.OK);

        Map<String, Object> tariff = tariffOf(valeDaRia);
        assertThat(call(
                        mvc.put()
                                .uri("/api/v1/franchises/{id}/tariff", valeDaRia)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"ratePerMinuteCents\": %s, \"finePerLateMinuteCents\": %s}"
                                        .formatted(tariff.get("ratePerMinuteCents"),
                                                tariff.get("finePerLateMinuteCents"))),
                        franchisee))
                .hasStatus(HttpStatus.OK);
    }

    @Test
    @Requirement("SCRUM-361")
    void franchisorReadsAnyFranchiseButDoesNotManageIt() {
        String franchisor = tokens.franchisor();

        assertThat(call(mvc.get().uri("/api/v1/franchises/{id}/subfleets", portoSereno), franchisor))
                .hasStatus(HttpStatus.OK);
        assertThat(call(mvc.get().uri("/api/v1/franchises/{id}/hubs", portoSereno), franchisor))
                .hasStatus(HttpStatus.OK);
        assertThat(call(mvc.get().uri("/api/v1/franchises/{id}/tariff", portoSereno), franchisor))
                .hasStatus(HttpStatus.OK);
        assertThat(call(mvc.get().uri("/api/v1/subfleets/{id}/hubs", farol), franchisor)).hasStatus(HttpStatus.OK);
        assertThat(call(mvc.get().uri("/api/v1/scooters/{id}/transfers", scooter.getId()), franchisor))
                .hasStatus(HttpStatus.OK);

        assertThat(defineTariff(portoSereno, franchisor)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(createSubfleet(portoSereno, TEST_SUBFLEET, franchisor)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(call(mvc.post().uri("/api/v1/subfleets/{id}/join-link", farol), franchisor))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(call(mvc.delete().uri("/api/v1/subfleets/{id}/join-link", farol), franchisor))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(registerHub(farol, franchisor)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(addScooter(farolHub.getId(), franchisor)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(transfer(scooter.getId(), jardimHub.getId(), franchisor)).hasStatus(HttpStatus.FORBIDDEN);
    }

    /** The franchisor reads the subfleet but not its join token; only who shares the link sees it. */
    @Test
    @Requirement("SCRUM-361")
    void franchisorReadsASubfleetWithoutItsJoinToken() {
        MvcTestResult result = call(mvc.get().uri("/api/v1/subfleets/{id}", farol), tokens.franchisor());

        assertThat(result).hasStatus(HttpStatus.OK);
        Map<String, Object> subfleet = json(result, "$");
        assertThat(subfleet).doesNotContainKey("joinToken").containsEntry("joinLinkActive", true);
    }

    /** US08: the manager reads their subfleet with the join link, to share it with the residents. */
    @Test
    @Requirement("SCRUM-361")
    void managerReadsTheirSubfleetWithTheJoinLink() {
        String token = jdbc.queryForObject("SELECT join_token FROM subfleets WHERE id = ?", String.class, acacias);

        MvcTestResult result = call(mvc.get().uri("/api/v1/subfleets/{id}", acacias), tokens.manager());

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("Residencial Quinta das Acácias");
        assertThat(result).bodyJson().extractingPath("$.joinToken").isEqualTo(token);
        assertThat(call(mvc.get().uri("/api/v1/subfleets/{id}/hubs", acacias), tokens.manager()))
                .hasStatus(HttpStatus.OK);
    }

    @Test
    @Requirement("SCRUM-361")
    void franchiseeReadsTheJoinLinkOfTheirSubfleets() {
        String token = jdbc.queryForObject("SELECT join_token FROM subfleets WHERE id = ?", String.class, jardim);

        assertThat(call(mvc.get().uri("/api/v1/subfleets/{id}", jardim), tokens.franchisee()))
                .bodyJson()
                .extractingPath("$.joinToken")
                .isEqualTo(token);
    }

    @Test
    @Requirement("SCRUM-361")
    void managerOnlyReadsTheirOwnSubfleet() {
        String manager = tokens.manager();

        assertThat(call(mvc.post().uri("/api/v1/subfleets/{id}/join-link", acacias), manager))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(call(mvc.delete().uri("/api/v1/subfleets/{id}/join-link", acacias), manager))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(call(mvc.get().uri("/api/v1/subfleets/{id}", jardim), manager)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(call(mvc.get().uri("/api/v1/franchises/{id}/subfleets", valeDaRia), manager))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(call(mvc.get().uri("/api/v1/franchises/{id}/tariff", valeDaRia), manager))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(registerHub(acacias, manager)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(addScooter(acaciasHub.getId(), manager)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(transfer(scooter.getId(), jardimHub.getId(), manager)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(call(mvc.get().uri("/api/v1/scooters/{id}/transfers", scooter.getId()), manager))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    @Requirement("SCRUM-361")
    void residentCannotManageTheFranchise() {
        String resident = residentToken();

        assertThat(call(mvc.get().uri("/api/v1/subfleets/{id}", acacias), resident)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(createSubfleet(valeDaRia, TEST_SUBFLEET, resident)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(defineTariff(valeDaRia, resident)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(transfer(scooter.getId(), jardimHub.getId(), resident)).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    @Requirement("SCRUM-361")
    void withoutATokenTheFranchiseEndpointsAreUnauthorized() {
        assertThat(call(mvc.get().uri("/api/v1/franchises"), null)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(call(mvc.get().uri("/api/v1/franchises/{id}/subfleets", valeDaRia), null))
                .hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(call(mvc.get().uri("/api/v1/franchises/{id}/hubs", valeDaRia), null))
                .hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(call(mvc.get().uri("/api/v1/franchises/{id}/tariff", valeDaRia), null))
                .hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(defineTariff(valeDaRia, null)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(createSubfleet(valeDaRia, TEST_SUBFLEET, null)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(call(mvc.get().uri("/api/v1/subfleets/{id}", acacias), null)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(call(mvc.post().uri("/api/v1/subfleets/{id}/join-link", acacias), null))
                .hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(call(mvc.delete().uri("/api/v1/subfleets/{id}/join-link", acacias), null))
                .hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(call(mvc.get().uri("/api/v1/subfleets/{id}/hubs", acacias), null))
                .hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(registerHub(jardim, null)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(addScooter(jardimHub.getId(), null)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(transfer(scooter.getId(), jardimHub.getId(), null)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(call(mvc.get().uri("/api/v1/scooters/{id}/transfers", scooter.getId()), null))
                .hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(jdbc.queryForObject("SELECT hub_id FROM scooters WHERE id = ?", Long.class, scooter.getId()))
                .isEqualTo(acaciasHub.getId());
    }

    private String residentToken() {
        return tokens.resident(
                jdbc.queryForObject("SELECT email FROM residents WHERE name = 'Tiago Mendes'", String.class));
    }

    private Map<String, Object> tariffOf(long franchiseId) {
        MvcTestResult result =
                call(mvc.get().uri("/api/v1/franchises/{id}/tariff", franchiseId), tokens.franchisor());
        assertThat(result).hasStatus(HttpStatus.OK);
        return json(result, "$");
    }

    private MvcTestResult createSubfleet(long franchiseId, String name, String authorization) {
        return call(
                mvc.post()
                        .uri("/api/v1/franchises/{id}/subfleets", franchiseId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"%s\"}".formatted(name)),
                authorization);
    }

    private MvcTestResult defineTariff(long franchiseId, String authorization) {
        return call(
                mvc.put()
                        .uri("/api/v1/franchises/{id}/tariff", franchiseId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ratePerMinuteCents\": 9, \"finePerLateMinuteCents\": 99}"),
                authorization);
    }

    private MvcTestResult registerHub(long subfleetId, String authorization) {
        return call(
                mvc.post()
                        .uri("/api/v1/subfleets/{id}/hubs", subfleetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"%s\", \"block\": \"Entrada\", \"capacity\": 4}"
                                .formatted(TEST_HUB + " novo " + UUID.randomUUID())),
                authorization);
    }

    private MvcTestResult addScooter(long hubId, String authorization) {
        return call(mvc.post().uri("/api/v1/hubs/{id}/scooters", hubId), authorization);
    }

    private MvcTestResult transfer(long scooterId, long hubId, String authorization) {
        return call(
                mvc.post()
                        .uri("/api/v1/scooters/{id}/transfers", scooterId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubId\": " + hubId + "}"),
                authorization);
    }

    private static MvcTestResult call(MockMvcTester.MockMvcRequestBuilder request, String authorization) {
        return (authorization == null ? request : request.header(HttpHeaders.AUTHORIZATION, authorization))
                .exchange();
    }

    private Subfleet subfleet(long id) {
        return subfleets.findById(id).orElseThrow();
    }

    private long id(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        assertThat(value).isNotNull();
        return value;
    }

    private <T> T json(MvcTestResult result, String path) {
        try {
            return JsonPath.read(result.getResponse().getContentAsString(), path);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
