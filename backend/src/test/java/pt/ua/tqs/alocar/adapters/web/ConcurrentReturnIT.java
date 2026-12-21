package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import com.jayway.jsonpath.JsonPath;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.TestTokens;
import pt.ua.tqs.alocar.TestcontainersConfiguration;
import pt.ua.tqs.alocar.application.TelemetryService;
import pt.ua.tqs.alocar.application.port.PaymentGateway;

/**
 * US04 and BR11, on a real PostgreSQL: the scooter detects a fault while its late return is being paid.
 * The payment service raises the fault itself, so the race does not depend on luck.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class, TestTokens.class})
class ConcurrentReturnIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TestTokens tokens;

    @Autowired
    private TelemetryService telemetry;

    @MockitoBean
    private PaymentGateway paymentGateway;

    private String tiago;
    private long tr001;

    @BeforeEach
    void setUp() {
        clock.setLocal(2026, 11, 23, 8, 35);
        tiago = tokens.resident(
                jdbc.queryForObject("SELECT email FROM residents WHERE name = 'Tiago Mendes'", String.class));
        tr001 = number("SELECT id FROM scooters WHERE code = 'TR-001'");
        when(paymentGateway.charge(anyLong(), anyLong(), anyString())).thenReturn(true);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM scooter_alerts WHERE scooter_id = ?", tr001);
        jdbc.update("DELETE FROM telemetry_readings WHERE scooter_id = ?", tr001);
        jdbc.update("DELETE FROM scooter_positions WHERE scooter_id = ?", tr001);
        jdbc.update("DELETE FROM maintenance_tickets WHERE scooter_id = ?", tr001);
        jdbc.update("DELETE FROM payments");
        jdbc.update("DELETE FROM uses");
        jdbc.update("UPDATE scooters SET status = 'AVAILABLE' WHERE id = ?", tr001);
    }

    @Test
    @Requirement("SCRUM-101")
    void br11AFaultDetectedWhileTheReturnIsBeingPaidKeepsTheScooterFromBeingAvailable() throws Exception {
        MvcTestResult started = post("/api/v1/uses", "{\"scooterId\": %d, \"durationMinutes\": 60}".formatted(tr001));
        assertThat(started).hasStatus(201);
        Number useId = JsonPath.read(started.getResponse().getContentAsString(), "$.id");
        clock.setLocal(2026, 11, 23, 9, 55);
        AtomicReference<CompletableFuture<Boolean>> fault = new AtomicReference<>();
        doAnswer(call -> {
                    fault.set(CompletableFuture.supplyAsync(() ->
                            telemetry.faultRaised("TR-001", "BRAKE_WEAR", "WARNING", null, clock.instant())));
                    giveTimeTo(fault.get());
                    return true;
                })
                .when(paymentGateway)
                .charge(anyLong(), anyLong(), anyString());

        MvcTestResult returned = post(
                "/api/v1/uses/" + useId + "/return",
                "{\"hubId\": %d}".formatted(number("SELECT hub_id FROM scooters WHERE id = " + tr001)));

        assertThat(returned).hasStatus(200);
        assertThat(fault.get().orTimeout(30, TimeUnit.SECONDS).join()).isTrue();
        assertThat(number("SELECT count(*) FROM maintenance_tickets WHERE closed_at IS NULL AND scooter_id = " + tr001))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM scooters WHERE id = ?", String.class, tr001))
                .isEqualTo("MAINTENANCE");
    }

    /** US12: the franchisee read the scooter before the return changed it, so the ticket has to be asked again. */
    @Test
    @Requirement("SCRUM-101")
    void aTicketOpenedFromAnAlertWhileTheReturnIsBeingPaidIsRefusedSayingTheScooterChanged() throws Exception {
        MvcTestResult started = post("/api/v1/uses", "{\"scooterId\": %d, \"durationMinutes\": 60}".formatted(tr001));
        assertThat(started).hasStatus(201);
        Number useId = JsonPath.read(started.getResponse().getContentAsString(), "$.id");
        telemetry.record("TR-001", clock.instant(), 40.631, -8.659, 40.0);
        long alert = number("SELECT id FROM scooter_alerts WHERE kind = 'SPEEDING' AND scooter_id = " + tr001);
        clock.setLocal(2026, 11, 23, 9, 55);
        AtomicReference<CompletableFuture<MvcTestResult>> ticket = new AtomicReference<>();
        doAnswer(call -> {
                    ticket.set(CompletableFuture.supplyAsync(() -> openTicketFrom(alert)));
                    giveTimeTo(ticket.get());
                    return true;
                })
                .when(paymentGateway)
                .charge(anyLong(), anyLong(), anyString());

        MvcTestResult returned = post(
                "/api/v1/uses/" + useId + "/return",
                "{\"hubId\": %d}".formatted(number("SELECT hub_id FROM scooters WHERE id = " + tr001)));

        assertThat(returned).hasStatus(200);
        MvcTestResult refused = ticket.get().orTimeout(30, TimeUnit.SECONDS).join();
        assertThat(refused).hasStatus(409);
        assertThat(refused).bodyJson().extractingPath("$.rule").isEqualTo("SCOOTER_NOT_AVAILABLE");
        assertThat(refused)
                .bodyJson()
                .extractingPath("$.detail")
                .isEqualTo("A trotinete mudou de estado entretanto; tente de novo");
        assertThat(openTicketFrom(alert)).hasStatus(201);
    }

    private MvcTestResult openTicketFrom(long alert) {
        return mvc.post()
                .uri("/api/v1/alerts/" + alert + "/ticket")
                .header(HttpHeaders.AUTHORIZATION, tokens.franchisee())
                .exchange();
    }

    /** The other request either ends now or waits for the return, so do not wait for it longer than this. */
    private static void giveTimeTo(CompletableFuture<?> other) throws Exception {
        try {
            other.get(1, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            // It is waiting for the return: go on.
        }
    }

    private MvcTestResult post(String uri, String body) {
        return mvc.post()
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, tiago)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    private long number(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        assertThat(value).isNotNull();
        return value;
    }
}
