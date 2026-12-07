package pt.ua.tqs.alocar.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import java.io.UnsupportedEncodingException;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.MutableClock;

/**
 * Steps for US09 (the residence manager sets the hub's opening days and hours). The hub, scooter,
 * resident and use come from {@link UseSteps} (same scenario); the opening hours go through the
 * REST API.
 */
public class HubHoursSteps {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private UseSteps uses;

    private MvcTestResult lastResult;

    @Quando("o gestor define o horário do hub {string} {dias} das {hora} às {hora}")
    public void managerSetsHours(String hub, Set<DayOfWeek> days, LocalTime opening, LocalTime closing) {
        lastResult = putOpeningHours(hub, days, "\"" + opening + "\"", "\"" + closing + "\"");
    }

    @Dado("que o gestor definiu o horário do hub {string} {dias} das {hora} às {hora}")
    public void managerHasSetHours(String hub, Set<DayOfWeek> days, LocalTime opening, LocalTime closing) {
        managerSetsHours(hub, days, opening, closing);
        hoursAccepted();
    }

    @Dado("que o gestor definiu o hub {string} aberto 24 horas {dias}")
    public void managerHasSetOpenAllDay(String hub, Set<DayOfWeek> days) {
        lastResult = putOpeningHours(hub, days, "null", "null");
        hoursAccepted();
    }

    @Dado("que o gestor definiu o hub {string} como sempre aberto")
    public void managerHasSetAlwaysOpen(String hub) {
        managerHasSetOpenAllDay(hub, Set.of(DayOfWeek.values()));
    }

    /** Days of the week of 23-29 November 2026 (Monday to Sunday), in Lisbon. */
    @Dado("que é {dia} às {hora}")
    public void timeIs(DayOfWeek day, LocalTime time) {
        clock.setLocal(2026, 11, 22 + day.getValue(), time.getHour(), time.getMinute());
    }

    @Então("o horário é aceite")
    public void hoursAccepted() {
        assertThat(lastResult).hasStatus(200);
    }

    @Então("o horário é recusado")
    public void hoursRefused() {
        assertThat(lastResult).hasStatus(400);
    }

    @E("a utilização de {string} fica com o aviso de que o hub fecha antes do fim previsto")
    public void useHasClosingWarning(String resident) {
        assertThat(closingWarningOf(resident)).isTrue();
    }

    @Então("a utilização de {string} fica sem aviso")
    public void useHasNoClosingWarning(String resident) {
        assertThat(closingWarningOf(resident)).isFalse();
    }

    private boolean closingWarningOf(String resident) {
        MvcTestResult use = mvc.get()
                .uri("/api/v1/uses/{id}", uses.activeUseOf(resident))
                .header(HttpHeaders.AUTHORIZATION, uses.authorizationOf(resident))
                .exchange();
        assertThat(use).hasStatus(200);
        try {
            return JsonPath.read(use.getResponse().getContentAsString(), "$.hubClosesBeforeExpectedEnd");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private MvcTestResult putOpeningHours(String hub, Set<DayOfWeek> days, String opening, String closing) {
        String openDays = days.stream().sorted().map(d -> "\"" + d + "\"").collect(Collectors.joining(", "));
        return mvc.put()
                .uri("/api/v1/hubs/{id}/opening-hours", uses.hubIdOf(hub))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"openDays\": [%s], \"openingTime\": %s, \"closingTime\": %s}"
                        .formatted(openDays, opening, closing))
                .exchange();
    }
}
