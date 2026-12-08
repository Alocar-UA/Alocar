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

/**
 * US13 through HTTP, service and JPA on a real PostgreSQL, with the seeded residence (Quinta das
 * Acácias): tickets are opened by reporting faults on TR-001 and TR-002 (US07). The seeded ticket of
 * TR-003 is left alone. Each test removes its tickets and puts the scooters back. BR12: Tiago reports
 * and picks up with his token, the demo franchisee of the residence reads and closes the tickets.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class, TestTokens.class})
class MaintenanceControllerIT {

    private static final String TIAGO = "tiago.mendes.1@exemplo.pt";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TestTokens tokens;

    private long franchise;
    private long tr001;
    private long tr002;

    @BeforeEach
    void setUp() {
        clock.setLocal(2026, 11, 23, 8, 35);
        franchise = id("""
                SELECT s.franchise_id FROM subfleets s WHERE s.name = 'Residencial Quinta das Acácias'""");
        tr001 = id("SELECT id FROM scooters WHERE code = 'TR-001'");
        tr002 = id("SELECT id FROM scooters WHERE code = 'TR-002'");
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM payments");
        jdbc.update("DELETE FROM uses");
        jdbc.update("DELETE FROM maintenance_tickets WHERE scooter_id IN (?, ?)", tr001, tr002);
        jdbc.update("UPDATE scooters SET status = 'AVAILABLE' WHERE id IN (?, ?)", tr001, tr002);
    }

    @Test
    @Requirement("SCRUM-101")
    void franchiseeSeesTheOpenTicketsWithTheNearestDeadlineFirst() {
        long first = reportFault(tr002, "Travão traseiro não trava");
        clock.setLocal(2026, 11, 23, 9, 0);
        long second = reportFault(tr001, "Pneu furado");

        MvcTestResult open = openTickets(franchise);

        assertThat(open).hasStatus(HttpStatus.OK);
        List<Integer> ids = json(open, "$[*].id");
        assertThat(ids).containsSubsequence((int) first, (int) second);
        assertThat(open)
                .bodyJson()
                .hasPathSatisfying(
                        "$[?(@.id == %d)].scooterCode".formatted(first),
                        v -> assertThat(v).asArray().containsExactly("TR-002"))
                .hasPathSatisfying(
                        "$[?(@.id == %d)].hubName".formatted(first),
                        v -> assertThat(v).asArray().containsExactly("Hub Bloco A"))
                .hasPathSatisfying(
                        "$[?(@.id == %d)].description".formatted(first),
                        v -> assertThat(v).asArray().containsExactly("Travão traseiro não trava"))
                .hasPathSatisfying(
                        "$[?(@.id == %d)].deadline".formatted(first),
                        v -> assertThat(v).asArray().containsExactly("2026-11-25T08:35:00Z"));
    }

    @Test
    @Requirement("SCRUM-101")
    void closingTheTicketMakesTheScooterAvailableAgain() {
        long ticket = reportFault(tr002, "Pneu furado");
        clock.setLocal(2026, 11, 24, 10, 0);

        assertThat(close(ticket))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.closedAt", v -> assertThat(v).asString().isEqualTo("2026-11-24T10:00:00Z"));

        assertThat(scooterStatus(tr002)).isEqualTo("AVAILABLE");
        assertThat(this.<List<Integer>>json(openTickets(franchise), "$[*].id")).doesNotContain((int) ticket);
        assertThat(pickUp(tr002)).as("BR11: the repaired scooter can be picked up").hasStatus(HttpStatus.CREATED);
    }

    @Test
    @Requirement("SCRUM-101")
    void br11ScooterStaysUnavailableWhileTheTicketIsOpen() {
        long ticket = reportFault(tr002, "Pneu furado");

        assertThat(pickUp(tr002))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying("$.rule", v -> assertThat(v).asString().isEqualTo("BR3"));
        assertThat(ticket(ticket))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.closedAt", v -> assertThat(v).isNull());
    }

    @Test
    @Requirement("SCRUM-101")
    void closedTicketIsNotClosedAgain() {
        long ticket = reportFault(tr002, "Pneu furado");
        assertThat(close(ticket)).hasStatus(HttpStatus.OK);

        assertThat(close(ticket))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying("$.rule", v -> assertThat(v).asString().isEqualTo("TICKET_CLOSED"));
    }

    @Test
    @Requirement("SCRUM-101")
    void ticketOfAScooterInUseIsNotClosed() {
        long ticket = reportFault(tr002, "Pneu furado");
        jdbc.update("UPDATE scooters SET status = 'IN_USE' WHERE id = ?", tr002);

        assertThat(close(ticket))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying(
                        "$.rule", v -> assertThat(v).asString().isEqualTo("SCOOTER_NOT_IN_MAINTENANCE"));
        assertThat(scooterStatus(tr002)).isEqualTo("IN_USE");
    }

    @Test
    @Requirement("SCRUM-101")
    void unknownTicketOrFranchiseIsNotFound() {
        assertThat(ticket(999_999L)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(close(999_999L)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(openTickets(999_999L)).hasStatus(HttpStatus.NOT_FOUND);
    }

    private long reportFault(long scooterId, String description) {
        MvcTestResult reported = mvc.post()
                .uri("/api/v1/scooters/{id}/faults", scooterId)
                .header(HttpHeaders.AUTHORIZATION, tokens.resident(TIAGO))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\": \"%s\"}".formatted(description))
                .exchange();
        assertThat(reported).hasStatus(HttpStatus.CREATED);
        return this.<Number>json(reported, "$.ticketId").longValue();
    }

    private MvcTestResult openTickets(long franchiseId) {
        return mvc.get()
                .uri("/api/v1/franchises/{id}/maintenance-tickets", franchiseId)
                .header(HttpHeaders.AUTHORIZATION, tokens.franchisee())
                .exchange();
    }

    private MvcTestResult ticket(long ticketId) {
        return mvc.get()
                .uri("/api/v1/maintenance-tickets/{id}", ticketId)
                .header(HttpHeaders.AUTHORIZATION, tokens.franchisee())
                .exchange();
    }

    private MvcTestResult close(long ticketId) {
        return mvc.post()
                .uri("/api/v1/maintenance-tickets/{id}/close", ticketId)
                .header(HttpHeaders.AUTHORIZATION, tokens.franchisee())
                .exchange();
    }

    private MvcTestResult pickUp(long scooterId) {
        return mvc.post()
                .uri("/api/v1/uses")
                .header(HttpHeaders.AUTHORIZATION, tokens.resident(TIAGO))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"scooterId\": %d, \"durationMinutes\": 30}".formatted(scooterId))
                .exchange();
    }

    private String scooterStatus(long scooterId) {
        return jdbc.queryForObject("SELECT status FROM scooters WHERE id = ?", String.class, scooterId);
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
