package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.util.List;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Stream;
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
 * SCRUM-1150 (US03): two pick-ups at exactly the same time, on a real PostgreSQL. The payment service
 * holds each charge until the other request is paying too (or for a second), so if both requests can
 * pass the checks, both always do: the race does not depend on luck.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class, TestTokens.class})
class ConcurrentPickUpIT {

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

    private final CyclicBarrier bothPaying = new CyclicBarrier(2);

    private String tiago;
    private String rita;
    private long tr001;
    private long tr002;

    @BeforeEach
    void setUp() {
        clock.setLocal(2026, 11, 23, 8, 35);
        tiago = tokenOf("Tiago Mendes");
        rita = tokenOf("Rita Faria");
        tr001 = number("SELECT id FROM scooters WHERE code = 'TR-001'");
        tr002 = number("SELECT id FROM scooters WHERE code = 'TR-002'");
        jdbc.update("DELETE FROM pick_up_refusals");
        when(paymentGateway.charge(anyLong(), anyLong(), anyString())).thenAnswer(call -> {
            waitForTheOtherRequest();
            return true;
        });
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM maintenance_tickets WHERE scooter_id = ?", tr001);
        jdbc.update("DELETE FROM payments");
        jdbc.update("DELETE FROM uses");
        jdbc.update("DELETE FROM pick_up_refusals");
        jdbc.update("UPDATE scooters SET status = 'AVAILABLE' WHERE status = 'IN_USE'");
    }

    @Test
    @Requirement("SCRUM-91")
    void br3OnlyOneOfTwoResidentsPicksUpTheSameScooterAtOnce() {
        List<MvcTestResult> answers = atOnce(() -> startUse(tiago, tr001), () -> startUse(rita, tr001));

        assertOneUseAndOneRefusal(answers, "BR3");
        // US15: the refused pick-up counts as one for lack of scooters, like any other.
        assertThat(number("SELECT count(*) FROM pick_up_refusals")).isEqualTo(1);
    }

    @Test
    @Requirement("SCRUM-91")
    void br6AResidentPicksUpOnlyOneOfTwoScootersAtOnce() {
        List<MvcTestResult> answers = atOnce(() -> startUse(tiago, tr001), () -> startUse(tiago, tr002));

        assertOneUseAndOneRefusal(answers, "BR6");
        assertThat(number("SELECT count(*) FROM scooters WHERE status = 'IN_USE'")).isEqualTo(1);
    }

    /** A double click: the scooter is not lacking, the resident already has it. */
    @Test
    @Requirement("SCRUM-91")
    void br6AResidentAskingTwiceForTheSameScooterAtOnceIsNotALackOfScooters() {
        List<MvcTestResult> answers = atOnce(() -> startUse(tiago, tr001), () -> startUse(tiago, tr001));

        assertOneUseAndOneRefusal(answers, "BR6");
        assertThat(number("SELECT count(*) FROM pick_up_refusals")).isZero();
    }

    /**
     * BR11: the scooter detects a fault while its pick-up is being paid. The use starts and the fault is
     * not lost: its ticket is open, so the scooter goes to maintenance when it is returned.
     */
    @Test
    @Requirement("SCRUM-101")
    void br11AFaultDetectedWhileThePickUpIsBeingPaidOpensItsTicket() {
        AtomicReference<CompletableFuture<Boolean>> fault = new AtomicReference<>();
        doAnswer(call -> {
                    fault.set(CompletableFuture.supplyAsync(() ->
                            telemetry.faultRaised("TR-001", "BRAKE_WEAR", "WARNING", null, clock.instant())));
                    giveTimeTo(fault.get());
                    return true;
                })
                .when(paymentGateway)
                .charge(anyLong(), anyLong(), anyString());

        assertThat(statusOf(startUse(tiago, tr001))).isEqualTo(HttpStatus.CREATED.value());

        assertThat(fault.get().orTimeout(30, TimeUnit.SECONDS).join()).isTrue();
        assertThat(number("SELECT count(*) FROM maintenance_tickets WHERE closed_at IS NULL AND scooter_id = " + tr001))
                .isEqualTo(1);
        assertThat(number("SELECT count(*) FROM scooters WHERE status = 'IN_USE' AND id = " + tr001))
                .isEqualTo(1);
    }

    private void assertOneUseAndOneRefusal(List<MvcTestResult> answers, String rule) {
        assertThat(answers)
                .extracting(ConcurrentPickUpIT::statusOf)
                .containsExactlyInAnyOrder(HttpStatus.CREATED.value(), HttpStatus.CONFLICT.value());
        MvcTestResult refused = answers.stream()
                .filter(answer -> statusOf(answer) == HttpStatus.CONFLICT.value())
                .findFirst()
                .orElseThrow();
        assertThat(refused)
                .bodyJson()
                .hasPathSatisfying("$.rule", v -> assertThat(v).asString().isEqualTo(rule));
        assertThat(number("SELECT count(*) FROM uses WHERE ended_at IS NULL")).isEqualTo(1);
        assertThat(number("SELECT count(*) FROM payments")).isEqualTo(1);
        // The refused resident is not charged for a use that did not start.
        verify(paymentGateway, times(1)).charge(anyLong(), anyLong(), anyString());
    }

    /** An exception no handler turned into an answer is what a client sees as a 500. */
    private static int statusOf(MvcTestResult answer) {
        return answer.getUnresolvedException() != null
                ? HttpStatus.INTERNAL_SERVER_ERROR.value()
                : answer.getResponse().getStatus();
    }

    @SafeVarargs
    private static List<MvcTestResult> atOnce(Supplier<MvcTestResult>... requests) {
        List<CompletableFuture<MvcTestResult>> running =
                Stream.of(requests).map(CompletableFuture::supplyAsync).toList();
        return running.stream()
                .map(answer -> answer.orTimeout(30, TimeUnit.SECONDS).join())
                .toList();
    }

    private void waitForTheOtherRequest() throws InterruptedException {
        try {
            bothPaying.await(1, TimeUnit.SECONDS);
        } catch (TimeoutException | BrokenBarrierException e) {
            // The other request never got to pay: go on alone.
        }
    }

    /** The fault reads the scooter now; it cannot end before the pick-up does, so do not wait for it. */
    private static void giveTimeTo(CompletableFuture<Boolean> fault) throws Exception {
        try {
            fault.get(1, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            // It is waiting for the pick-up: go on.
        }
    }

    private MvcTestResult startUse(String token, long scooterId) {
        return mvc.post()
                .uri("/api/v1/uses")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"scooterId\": %d, \"durationMinutes\": 60}".formatted(scooterId))
                .exchange();
    }

    /** BR12: the token of a seeded resident. */
    private String tokenOf(String name) {
        return tokens.resident(
                jdbc.queryForObject("SELECT email FROM residents WHERE name = ?", String.class, name));
    }

    private long number(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        assertThat(value).isNotNull();
        return value;
    }
}
