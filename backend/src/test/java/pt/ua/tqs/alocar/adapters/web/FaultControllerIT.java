package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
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

/**
 * US07 through HTTP, service and JPA on a real PostgreSQL, using the seeded residence (Quinta das
 * Acácias): TR-002 is available and TR-003 is in maintenance. Each test puts TR-002 back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class, TestTokens.class})
class FaultControllerIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TestTokens tokens;

    private long tiago;
    private long tr002;
    private long tr003InMaintenance;

    @BeforeEach
    void setUp() {
        clock.setLocal(2026, 11, 23, 8, 35);
        tiago = id("SELECT id FROM residents WHERE name = 'Tiago Mendes'");
        tr002 = id("SELECT id FROM scooters WHERE code = 'TR-002'");
        tr003InMaintenance = id("SELECT id FROM scooters WHERE code = 'TR-003'");
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM payments");
        jdbc.update("DELETE FROM uses");
        // US13 (SCRUM-101): tickets are kept in the database now, so the ones opened here are removed.
        jdbc.update("DELETE FROM maintenance_tickets WHERE scooter_id = (SELECT id FROM scooters WHERE code = 'TR-002')");
        jdbc.update("UPDATE scooters SET status = 'AVAILABLE' WHERE code = 'TR-002'");
    }

    @Test
    @Requirement("SCRUM-95")
    void residentReportsAFaultAndTheScooterGoesToMaintenance() {
        MvcTestResult reported = report(tr002, "Travão traseiro não trava");

        // US13 (SCRUM-101): the ticket has a URL now, so the 201 carries its Location (TODO of US07).
        assertThat(reported)
                .hasStatus(HttpStatus.CREATED)
                .containsHeader(HttpHeaders.LOCATION)
                .bodyJson()
                .hasPathSatisfying("$.ticketId", v -> assertThat(v).asNumber().isNotNull())
                .hasPathSatisfying("$.scooterId", v -> assertThat(v).asNumber().isEqualTo((int) tr002))
                .hasPathSatisfying("$.scooterStatus", v -> assertThat(v).asString().isEqualTo("MAINTENANCE"))
                .hasPathSatisfying(
                        "$.description", v -> assertThat(v).asString().isEqualTo("Travão traseiro não trava"))
                .hasPathSatisfying("$.reportedAt", v -> assertThat(v).asString().isEqualTo("2026-11-23T08:35:00Z"))
                .hasPathSatisfying("$.deadline", v -> assertThat(v).asString().isEqualTo("2026-11-25T08:35:00Z"));
        assertThat(scooterStatus("TR-002")).isEqualTo("MAINTENANCE");
        assertThat(mvc.get()
                        .uri(reported.getResponse().getHeader(HttpHeaders.LOCATION))
                        .header(HttpHeaders.AUTHORIZATION, tokens.franchisee()))
                .as("the Location opens the ticket (for the franchisee, BR12)")
                .hasStatus(HttpStatus.OK);
    }

    @Test
    @Requirement("SCRUM-95")
    void br11ScooterWithAReportedFaultCannotBePickedUp() {
        assertThat(report(tr002, "Pneu furado")).hasStatus(HttpStatus.CREATED);

        assertThat(mvc.post()
                        .uri("/api/v1/uses")
                        .header(HttpHeaders.AUTHORIZATION, asTiago())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scooterId\": %d, \"durationMinutes\": 30}".formatted(tr002)))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying("$.rule", v -> assertThat(v).asString().isEqualTo("BR3"));
    }

    @Test
    @Requirement("SCRUM-95")
    void scooterAlreadyInMaintenanceIsRefused() {
        assertThat(report(tr003InMaintenance, "Pneu furado"))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying("$.rule", v -> assertThat(v).asString().isEqualTo("SCOOTER_NOT_AVAILABLE"));
    }

    @Test
    @Requirement("SCRUM-95")
    void descriptionMustHaveTextAndAtMost500Characters() {
        assertThat(report(tr002, "a".repeat(501))).as("501 characters").hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(report(tr002, "   ")).as("only spaces").hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(scooterStatus("TR-002")).as("refused reports change nothing").isEqualTo("AVAILABLE");

        assertThat(report(tr002, "a".repeat(500))).as("500 characters").hasStatus(HttpStatus.CREATED);
    }

    @Test
    @Requirement("SCRUM-95")
    void unknownScooterIsNotFound() {
        assertThat(report(999_999L, "Pneu furado")).hasStatus(HttpStatus.NOT_FOUND);
    }

    private MvcTestResult report(long scooterId, String description) {
        return mvc.post()
                .uri("/api/v1/scooters/{id}/faults", scooterId)
                .header(HttpHeaders.AUTHORIZATION, asTiago())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\": \"%s\"}".formatted(description))
                .exchange();
    }

    /** BR12: the resident reporting is the token's (Tiago Mendes, seeded with a demo account). */
    private String asTiago() {
        String email = jdbc.queryForObject("SELECT email FROM residents WHERE id = ?", String.class, tiago);
        return tokens.resident(email);
    }

    private String scooterStatus(String code) {
        return jdbc.queryForObject("SELECT status FROM scooters WHERE code = ?", String.class, code);
    }

    private long id(String sql) {
        Long id = jdbc.queryForObject(sql, Long.class);
        assertThat(id).isNotNull();
        return id;
    }
}
