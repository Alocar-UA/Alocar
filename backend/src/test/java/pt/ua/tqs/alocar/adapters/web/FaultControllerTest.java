package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.application.BusinessRuleException;
import pt.ua.tqs.alocar.application.FaultService;
import pt.ua.tqs.alocar.application.NotFoundException;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.MaintenancePolicy;
import pt.ua.tqs.alocar.domain.MaintenanceTicket;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterStatus;

/**
 * US07: the HTTP contract of a fault report, with the service mocked (no database needed). The
 * security filters are off and the resident's JWT is given directly; BR12 is covered by
 * AccessControlIT.
 */
@WebMvcTest(FaultController.class)
@AutoConfigureMockMvc(addFilters = false)
class FaultControllerTest {

    private static final Instant NOW = Instant.parse("2026-11-23T08:35:00Z");

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private FaultService faultService;

    @Test
    @Requirement("SCRUM-95")
    void reportAnswers201WithTheTicketAndItsLocation() {
        when(faultService.report(100L, 2L, "Pneu furado"))
                .thenReturn(ticket(7L, 2L, "Pneu furado"));

        // US13 (SCRUM-101): the ticket has a URL now, so the 201 carries its Location (TODO of US07).
        assertThat(report(2L, "{\"description\": \"  Pneu furado  \"}"))
                .hasStatus(HttpStatus.CREATED)
                .hasHeader(HttpHeaders.LOCATION, "/api/v1/maintenance-tickets/7")
                .bodyJson()
                .hasPathSatisfying("$.ticketId", v -> assertThat(v).asNumber().isEqualTo(7))
                .hasPathSatisfying("$.scooterId", v -> assertThat(v).asNumber().isEqualTo(2))
                .hasPathSatisfying("$.scooterStatus", v -> assertThat(v).asString().isEqualTo("MAINTENANCE"))
                .hasPathSatisfying("$.description", v -> assertThat(v).asString().isEqualTo("Pneu furado"))
                .hasPathSatisfying("$.reportedAt", v -> assertThat(v).asString().isEqualTo("2026-11-23T08:35:00Z"))
                .hasPathSatisfying("$.deadline", v -> assertThat(v).asString().isEqualTo("2026-11-25T08:35:00Z"));
    }

    @Test
    @Requirement("SCRUM-95")
    void descriptionMustHaveTextAndAtMost500Characters() {
        when(faultService.report(anyLong(), anyLong(), anyString()))
                .thenReturn(ticket(7L, 2L, "a".repeat(500)));

        assertThat(report(2L, body("a".repeat(501)))).as("501 characters").hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(report(2L, body("   "))).as("only spaces").hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(report(2L, "{}")).as("no description").hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(report(2L, body("a".repeat(500)))).as("500 characters").hasStatus(HttpStatus.CREATED);
    }

    @Test
    @Requirement("SCRUM-95")
    void theResidentIsTheTokensNotOneInTheBody() {
        when(faultService.report(100L, 2L, "Pneu furado")).thenReturn(ticket(7L, 2L, "Pneu furado"));

        assertThat(report(2L, "{\"residentId\": 999, \"description\": \"Pneu furado\"}"))
                .hasStatus(HttpStatus.CREATED);
        verify(faultService).report(100L, 2L, "Pneu furado");
    }

    @Test
    @Requirement("SCRUM-95")
    void refusedReportAnswers409WithTheRule() {
        when(faultService.report(any(), any(), any()))
                .thenThrow(new BusinessRuleException("SCOOTER_NOT_AVAILABLE", "Só se reportam avarias de trotinetes disponíveis"));

        assertThat(report(2L, body("Pneu furado")))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying("$.rule", v -> assertThat(v).asString().isEqualTo("SCOOTER_NOT_AVAILABLE"));
    }

    @Test
    @Requirement("SCRUM-95")
    void unknownScooterAnswers404() {
        when(faultService.report(any(), any(), any())).thenThrow(new NotFoundException("Scooter 999 not found"));

        assertThat(report(999L, body("Pneu furado"))).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    @Requirement("SCRUM-95")
    void invalidRequestDoesNotReachTheService() {
        report(2L, body(""));

        verifyNoInteractions(faultService);
    }

    private MvcTestResult report(long scooterId, String json) {
        return mvc.post()
                .uri("/api/v1/scooters/{id}/faults", scooterId)
                .principal(residentToken(100L))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();
    }

    private static String body(String description) {
        return "{\"description\": \"%s\"}".formatted(description);
    }

    /** BR12: what the resource server puts in the request for a resident's token. */
    private static JwtAuthenticationToken residentToken(long residentId) {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "HS256")
                .subject("1")
                .claim("role", "RESIDENT")
                .claim("residentId", residentId)
                .build();
        return new JwtAuthenticationToken(jwt);
    }

    /** US13 (SCRUM-101): the ticket is the database entity now, opened as a fault report opens it. */
    private static MaintenanceTicket ticket(long id, long scooterId, String description) {
        Scooter scooter = new Scooter("TR-002", new Hub("Hub Bloco A", "A", 8), ScooterStatus.MAINTENANCE);
        ReflectionTestUtils.setField(scooter, "id", scooterId);
        MaintenanceTicket ticket =
                MaintenanceTicket.open(scooter, description, NOW, new MaintenancePolicy(Duration.ofHours(48)));
        ReflectionTestUtils.setField(ticket, "id", id);
        return ticket;
    }
}
