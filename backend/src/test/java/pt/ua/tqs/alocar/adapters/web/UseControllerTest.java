package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.application.UseService;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.Use;

/**
 * US05: the use shows the return warning at the current time (service mocked, no database). The
 * security filters are off: this slice checks the response, BR12 is covered by AccessControlIT.
 */
@WebMvcTest(UseController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(TestClockConfiguration.class)
class UseControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private MutableClock clock;

    @MockitoBean
    private UseService useService;

    @BeforeEach
    void useEndingAt1235() {
        Subfleet acacias = withId(new Subfleet(new Franchise("Vale da Ria"), "Residencial Quinta das Acácias"), 1L);
        Hub hubA = withId(new Hub("Hub Bloco A", "A", 8, acacias, null, null), 10L);
        Resident tiago = withId(new Resident("Tiago Mendes", "tiago.mendes@exemplo.pt", acacias), 100L);
        Scooter scooter = withId(new Scooter("TR-001", hubA, ScooterStatus.IN_USE), 1000L);
        Use use = withId(new Use(tiago, scooter, Instant.parse("2026-11-23T08:35:00Z"), 240, 1200), 5L);
        when(useService.get(5L)).thenReturn(use);
    }

    @Test
    @Requirement("SCRUM-93")
    void getShowsTheReturnWarningTenMinutesBeforeTheEnd() {
        clock.setLocal(2026, 11, 23, 12, 25);

        assertThat(mvc.get().uri("/api/v1/uses/{id}", 5L))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.returnWarning", v -> assertThat(v).asString().isEqualTo("ENDS_SOON"));
    }

    @Test
    @Requirement("SCRUM-93")
    void getShowsNoWarningEarlier() {
        clock.setLocal(2026, 11, 23, 12, 24);

        assertThat(mvc.get().uri("/api/v1/uses/{id}", 5L))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.returnWarning", v -> assertThat(v).isNull());
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
