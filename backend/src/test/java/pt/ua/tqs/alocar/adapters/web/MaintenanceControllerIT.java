package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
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
import org.springframework.transaction.support.TransactionTemplate;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.TestTokens;
import pt.ua.tqs.alocar.TestcontainersConfiguration;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;

/**
 * US13 through HTTP, service and JPA on a real PostgreSQL, with the seeded residence (Quinta das
 * Acácias): tickets are opened by reporting faults on TR-001 and TR-002 (US07). The seeded ticket of
 * TR-003 is left alone. Each test removes its tickets and puts the scooters back. BR12: Tiago reports
 * and picks up with his token, the demo franchisee of the residence reads and closes the tickets; the
 * franchisor and the manager of the residence only read them, the resident does not read them.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class, TestTokens.class})
class MaintenanceControllerIT {

    private static final String TIAGO = "tiago.mendes.1@exemplo.pt";
    private static final String OTHER_FRANCHISEE = "franqueado.maintenancecontrollerit@exemplo.pt";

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
    private TransactionTemplate transactions;

    private long franchise;
    private long acacias;
    private long jardim;
    private long tr001;
    private long tr002;

    @BeforeEach
    void setUp() {
        clock.setLocal(2026, 11, 23, 8, 35);
        franchise = id("""
                SELECT s.franchise_id FROM subfleets s WHERE s.name = 'Residencial Quinta das Acácias'""");
        acacias = id("SELECT min(id) FROM subfleets WHERE name = 'Residencial Quinta das Acácias'");
        jardim = id("SELECT min(id) FROM subfleets WHERE name = 'Condomínio Jardim do Rio'");
        tr001 = id("SELECT id FROM scooters WHERE code = 'TR-001'");
        tr002 = id("SELECT id FROM scooters WHERE code = 'TR-002'");
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM payments");
        jdbc.update("DELETE FROM uses");
        jdbc.update("DELETE FROM maintenance_tickets WHERE scooter_id IN (?, ?)", tr001, tr002);
        jdbc.update("UPDATE scooters SET status = 'AVAILABLE' WHERE id IN (?, ?)", tr001, tr002);
        jdbc.update("DELETE FROM accounts WHERE email = ?", OTHER_FRANCHISEE);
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
    void ticketOfALostScooterIsClosedAndTheScooterStaysOutOfTheFleet() {
        long ticket = reportFault(tr002, "Pneu furado");
        jdbc.update("UPDATE scooters SET status = 'RETIRED' WHERE id = ?", tr002);

        assertThat(close(ticket))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.scooterStatus")
                .isEqualTo("RETIRED");
        assertThat(scooterStatus(tr002)).isEqualTo("RETIRED");
        assertThat(this.<List<Integer>>json(openTickets(franchise), "$[*].id")).doesNotContain((int) ticket);
    }

    /** Otherwise the scooter would be in maintenance without a ticket, and nothing could take it out. */
    @Test
    @Requirement("SCRUM-101")
    void aLostScooterThatComesBackWhileItsTicketIsBeingClosedKeepsTheTicket() {
        long ticket = reportFault(tr002, "Pneu furado");
        jdbc.update("UPDATE scooters SET status = 'RETIRED' WHERE id = ?", tr002);

        CompletableFuture<MvcTestResult> closing = transactions.execute(status -> {
            jdbc.update("UPDATE scooters SET status = 'MAINTENANCE', version = version + 1 WHERE id = ?", tr002);
            CompletableFuture<MvcTestResult> close = CompletableFuture.supplyAsync(() -> close(ticket));
            giveTimeTo(close);
            return close;
        });

        assertThat(closing.orTimeout(30, TimeUnit.SECONDS).join()).hasStatus(HttpStatus.CONFLICT);
        assertThat(this.<List<Integer>>json(openTickets(franchise), "$[*].id")).contains((int) ticket);
        assertThat(close(ticket)).hasStatus(HttpStatus.OK);
        assertThat(scooterStatus(tr002)).isEqualTo("AVAILABLE");
    }

    /** The request either ends now or waits for the scooter, so do not wait for it longer than this. */
    private static void giveTimeTo(CompletableFuture<?> request) {
        try {
            request.get(1, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            // It is waiting: go on.
        } catch (InterruptedException | ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @Requirement("SCRUM-101")
    void unknownTicketOrFranchiseIsNotFound() {
        assertThat(ticket(999_999L)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(close(999_999L)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(openTickets(999_999L)).hasStatus(HttpStatus.NOT_FOUND);
    }

    /** BR12: the manager of Quinta das Acácias follows its tickets, but does not close them. */
    @Test
    @Requirement("SCRUM-101")
    void managerReadsTheTicketsOfTheirResidenceButDoesNotCloseThem() {
        long ticket = reportFault(tr002, "Pneu furado");

        MvcTestResult open = openTicketsOfResidence(acacias, tokens.manager());
        assertThat(open).hasStatus(HttpStatus.OK);
        assertThat(this.<List<Integer>>json(open, "$[*].id")).contains((int) ticket);
        assertThat(ticket(ticket, tokens.manager())).hasStatus(HttpStatus.OK);

        assertThat(close(ticket, tokens.manager())).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(openTicketsOfResidence(jardim, tokens.manager()))
                .as("another residence of the same franchise")
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(openTickets(franchise, tokens.manager())).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(scooterStatus(tr002)).isEqualTo("MAINTENANCE");
    }

    @Test
    @Requirement("SCRUM-101")
    void franchiseeAlsoReadsTheTicketsOfOneResidence() {
        long ticket = reportFault(tr002, "Pneu furado");

        MvcTestResult open = openTicketsOfResidence(acacias, tokens.franchisee());

        assertThat(open).hasStatus(HttpStatus.OK);
        assertThat(this.<List<Integer>>json(open, "$[*].id")).contains((int) ticket);
        assertThat(this.<List<Integer>>json(openTicketsOfResidence(jardim, tokens.franchisee()), "$[*].id"))
                .as("the ticket is only in the residence of its scooter")
                .doesNotContain((int) ticket);
    }

    @Test
    @Requirement("SCRUM-101")
    void franchisorReadsTheTicketsButDoesNotCloseThem() {
        long ticket = reportFault(tr002, "Pneu furado");

        assertThat(openTickets(franchise, tokens.franchisor())).hasStatus(HttpStatus.OK);
        assertThat(ticket(ticket, tokens.franchisor())).hasStatus(HttpStatus.OK);
        assertThat(close(ticket, tokens.franchisor())).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(scooterStatus(tr002)).isEqualTo("MAINTENANCE");
    }

    @Test
    @Requirement("SCRUM-101")
    void franchiseeOfAnotherCityNeitherReadsNorClosesTheTicket() {
        long ticket = reportFault(tr002, "Pneu furado");
        long portoSereno = id("SELECT id FROM franchises WHERE city = 'Porto Sereno'");
        String other = tokens.forAccount(
                accounts.save(Account.invitedFranchisee(portoSereno, OTHER_FRANCHISEE, clock.instant())));

        assertThat(openTickets(franchise, other)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(openTicketsOfResidence(acacias, other)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(ticket(ticket, other)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(close(ticket, other)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(scooterStatus(tr002)).isEqualTo("MAINTENANCE");
    }

    /** The resident gets the ticket's address when reporting (US07), but reading it is for the staff. */
    @Test
    @Requirement("SCRUM-101")
    void residentWhoReportedDoesNotReadTheTicket() {
        long ticket = reportFault(tr002, "Pneu furado");

        assertThat(ticket(ticket, tokens.resident(TIAGO))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(close(ticket, tokens.resident(TIAGO))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(openTicketsOfResidence(acacias, tokens.resident(TIAGO))).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    @Requirement("SCRUM-101")
    void unknownResidenceIsNotFound() {
        assertThat(openTicketsOfResidence(999_999L, tokens.franchisee())).hasStatus(HttpStatus.NOT_FOUND);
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
        return openTickets(franchiseId, tokens.franchisee());
    }

    private MvcTestResult openTickets(long franchiseId, String authorization) {
        return mvc.get()
                .uri("/api/v1/franchises/{id}/maintenance-tickets", franchiseId)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .exchange();
    }

    private MvcTestResult openTicketsOfResidence(long subfleetId, String authorization) {
        return mvc.get()
                .uri("/api/v1/subfleets/{id}/maintenance-tickets", subfleetId)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .exchange();
    }

    private MvcTestResult ticket(long ticketId) {
        return ticket(ticketId, tokens.franchisee());
    }

    private MvcTestResult ticket(long ticketId, String authorization) {
        return mvc.get()
                .uri("/api/v1/maintenance-tickets/{id}", ticketId)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .exchange();
    }

    private MvcTestResult close(long ticketId) {
        return close(ticketId, tokens.franchisee());
    }

    private MvcTestResult close(long ticketId, String authorization) {
        return mvc.post()
                .uri("/api/v1/maintenance-tickets/{id}/close", ticketId)
                .header(HttpHeaders.AUTHORIZATION, authorization)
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
