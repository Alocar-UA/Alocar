package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.LocalTime;
import java.util.List;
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
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/**
 * BR12 for hubs: lists are limited to the caller's scope, and the opening hours are changed only by
 * the manager of the hub's residence or the franchisee of its franchise. The hubs of «Condomínio
 * Jardim do Rio» (Vale da Ria) and «Residência Farol Azul» (Porto Sereno) are created here with a
 * unique suffix and removed afterwards.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class, TestTokens.class})
class HubAccessIT {

    private static final String HOURS =
            """
            {"openDays": ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY"],
             "openingTime": "08:00", "closingTime": "20:00"}""";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestTokens tokens;

    @Autowired
    private HubRepository hubs;

    @Autowired
    private SubfleetRepository subfleets;

    private long hubA;
    private Hub jardimHub;
    private Hub farolHub;

    @BeforeEach
    void setUp() {
        hubA = jdbc.queryForObject("SELECT id FROM hubs WHERE name = 'Hub Bloco A'", Long.class);
        String suffix = " " + UUID.randomUUID();
        jardimHub = hubs.save(new Hub("Hub Jardim" + suffix, "-", 5, subfleet("Condomínio Jardim do Rio"),
                LocalTime.of(7, 0), LocalTime.of(23, 0)));
        farolHub = hubs.save(new Hub("Hub Farol" + suffix, "-", 5, subfleet("Residência Farol Azul"),
                LocalTime.of(7, 0), LocalTime.of(23, 0)));
    }

    @AfterEach
    void cleanUp() {
        hubs.deleteAll(List.of(jardimHub, farolHub));
        jdbc.update("UPDATE hubs SET open_days = 127, opening_time = '07:00', closing_time = '23:00'"
                + " WHERE name IN ('Hub Bloco A', 'Hub Bloco B')");
    }

    @Test
    @Requirement("SCRUM-361")
    void managerListsOnlyTheHubsOfTheirResidence() {
        assertThat(list(tokens.manager()))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$[*].name")
                .asArray()
                .contains("Hub Bloco A", "Hub Bloco B", "Hub Garagem Central")
                .doesNotContain(jardimHub.getName(), farolHub.getName());
    }

    @Test
    @Requirement("SCRUM-361")
    void franchiseeListsTheHubsOfTheirFranchiseOnly() {
        assertThat(list(tokens.franchisee()))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$[*].name")
                .asArray()
                .contains("Hub Bloco A", jardimHub.getName())
                .doesNotContain(farolHub.getName());
    }

    @Test
    @Requirement("SCRUM-361")
    void franchisorListsAllHubs() {
        assertThat(list(tokens.franchisor()))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$[*].name")
                .asArray()
                .contains("Hub Bloco A", jardimHub.getName(), farolHub.getName());
    }

    @Test
    @Requirement("SCRUM-361")
    void residentListsTheHubsOfTheirResidence() {
        String email = jdbc.queryForObject("SELECT email FROM residents WHERE name = 'Tiago Mendes'", String.class);

        assertThat(list(tokens.resident(email)))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$[*].name")
                .asArray()
                .contains("Hub Bloco A")
                .doesNotContain(jardimHub.getName(), farolHub.getName());
    }

    @Test
    @Requirement("SCRUM-361")
    void managerChangesTheHoursOfAHubOfTheirResidence() {
        assertThat(putHours(hubA, tokens.manager())).hasStatus(HttpStatus.OK);
    }

    @Test
    @Requirement("SCRUM-361")
    void managerCannotChangeTheHoursOfAnotherResidenceOfTheSameFranchise() {
        assertThat(putHours(jardimHub.getId(), tokens.manager())).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(openingTimeOf(jardimHub.getId())).isEqualTo("07:00:00");
    }

    @Test
    @Requirement("SCRUM-361")
    void managerCannotChangeTheHoursOfAnotherFranchisesHub() {
        assertThat(putHours(farolHub.getId(), tokens.manager())).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(openingTimeOf(farolHub.getId())).isEqualTo("07:00:00");
    }

    @Test
    @Requirement("SCRUM-361")
    void franchiseeChangesTheHoursOfTheirFranchisesHubs() {
        assertThat(putHours(hubA, tokens.franchisee())).hasStatus(HttpStatus.OK);
        assertThat(putHours(jardimHub.getId(), tokens.franchisee())).hasStatus(HttpStatus.OK);
        assertThat(putHours(farolHub.getId(), tokens.franchisee())).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    @Requirement("SCRUM-361")
    void residentAndFranchisorCannotChangeTheHours() {
        String email = jdbc.queryForObject("SELECT email FROM residents WHERE name = 'Tiago Mendes'", String.class);

        assertThat(putHours(hubA, tokens.resident(email))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(putHours(hubA, tokens.franchisor())).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    @Requirement("SCRUM-361")
    void scootersOfAHubAreReadWithinTheScopeOnly() {
        assertThat(scooters(hubA, tokens.manager())).hasStatus(HttpStatus.OK);
        assertThat(scooters(hubA, tokens.franchisor())).hasStatus(HttpStatus.OK);
        assertThat(scooters(jardimHub.getId(), tokens.manager())).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(scooters(farolHub.getId(), tokens.franchisee())).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    @Requirement("SCRUM-361")
    void withoutATokenTheHubEndpointsAreUnauthorized() {
        assertThat(list(null)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(putHours(hubA, null)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(scooters(hubA, null)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private Subfleet subfleet(String name) {
        Long id = jdbc.queryForObject("SELECT id FROM subfleets WHERE name = ?", Long.class, name);
        return subfleets.findById(id).orElseThrow();
    }

    private String openingTimeOf(long hubId) {
        return jdbc.queryForObject("SELECT opening_time::text FROM hubs WHERE id = ?", String.class, hubId);
    }

    private MvcTestResult list(String authorization) {
        return with(mvc.get().uri("/api/v1/hubs"), authorization);
    }

    private MvcTestResult scooters(long hubId, String authorization) {
        return with(mvc.get().uri("/api/v1/hubs/{id}/scooters", hubId), authorization);
    }

    private MvcTestResult putHours(long hubId, String authorization) {
        return with(
                mvc.put()
                        .uri("/api/v1/hubs/{id}/opening-hours", hubId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(HOURS),
                authorization);
    }

    private static MvcTestResult with(
            MockMvcTester.MockMvcRequestBuilder request,
            String authorization) {
        return (authorization == null ? request : request.header(HttpHeaders.AUTHORIZATION, authorization))
                .exchange();
    }
}
