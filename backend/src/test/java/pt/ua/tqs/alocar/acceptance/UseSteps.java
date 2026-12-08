package pt.ua.tqs.alocar.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/**
 * Steps for US03 (pick up), US04 (return), US06 (history of uses and payments), US07 (fault report) and US14 (tariff). Each scenario creates its own residence, hub, scooters
 * and residents (names get a unique suffix in the database), so scenarios do not depend on each other.
 * Requests go through the REST API.
 */
public class UseSteps {

    private static final AtomicInteger SCENARIO = new AtomicInteger();

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private SubfleetRepository subfleets;

    @Autowired
    private FranchiseRepository franchises;

    @Autowired
    private HubRepository hubs;

    @Autowired
    private ScooterRepository scooters;

    @Autowired
    private ResidentRepository residents;

    private final String suffix = " #" + SCENARIO.incrementAndGet();
    private final Map<String, Subfleet> subfleetByName = new HashMap<>();
    private final Map<String, Hub> hubByName = new HashMap<>();
    private final Map<String, Scooter> scooterByCode = new HashMap<>();
    private final Map<String, Resident> residentByName = new HashMap<>();
    private final Map<String, Long> activeUseByResident = new HashMap<>();
    private MvcTestResult lastResult;
    private Franchise franchise;
    private Long lastTicketId;

    @Dado("a residência {string} com o hub {string} aberto das {hora} às {hora}")
    public void residenceWithHub(String residence, String hub, LocalTime opening, LocalTime closing) {
        Subfleet subfleet = subfleetByName.computeIfAbsent(residence, n -> subfleets.save(new Subfleet(franchise(), n + suffix)));
        hubByName.put(hub, hubs.save(new Hub(hub + suffix, "-", 10, subfleet, opening, closing)));
    }

    @Dado("a trotinete {string} disponível no hub {string}")
    public void availableScooter(String code, String hub) {
        scooterByCode.put(
                code, scooters.save(new Scooter(code + suffix, hubByName.get(hub), ScooterStatus.AVAILABLE)));
    }

    @Dado("o residente {string} da residência {string}")
    public void resident(String name, String residence) {
        residentByName.put(name, residents.save(new Resident(name, emailOf(name), subfleetByName.get(residence))));
    }

    @Dado("que são {hora} de segunda-feira")
    public void timeIs(LocalTime time) {
        clock.setLocal(2026, 11, 23, time.getHour(), time.getMinute());
    }

    @Dado("o residente {string} tem a trotinete {string} desde as {hora} por {int} minutos")
    public void residentHasScooter(String resident, String code, LocalTime time, int minutes) {
        timeIs(time);
        residentPicksUp(resident, code, minutes);
        assertThat(lastResult).hasStatus2xxSuccessful();
    }

    @Quando("o residente {string} levanta a trotinete {string} por {int} minutos")
    public void residentPicksUp(String resident, String code, int minutes) {
        lastResult = mvc.post()
                .uri("/api/v1/uses")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"residentId\": %d, \"scooterId\": %d, \"durationMinutes\": %d}"
                        .formatted(residentByName.get(resident).getId(), scooterByCode.get(code).getId(), minutes))
                .exchange();
        if (lastResult.getResponse().getStatus() == 201) {
            activeUseByResident.put(resident, jsonNumber("$.id").longValue());
        }
    }

    @Quando("o residente {string} devolve a trotinete no hub {string} às {hora}")
    public void residentReturns(String resident, String hub, LocalTime time) {
        timeIs(time);
        lastResult = mvc.post()
                .uri("/api/v1/uses/{id}/return", activeUseByResident.get(resident))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"hubId\": %d}".formatted(hubByName.get(hub).getId()))
                .exchange();
    }

    /** US07: the resident describes what is wrong with the scooter. */
    @Quando("o residente {string} reporta uma avaria na trotinete {string}: {string}")
    public void residentReportsFault(String resident, String code, String description) {
        lastResult = mvc.post()
                .uri("/api/v1/scooters/{id}/faults", scooterByCode.get(code).getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"residentId\": %d, \"description\": \"%s\"}"
                        .formatted(residentByName.get(resident).getId(), description))
                .exchange();
        if (lastResult.getResponse().getStatus() == 201) {
            lastTicketId = jsonNumber("$.ticketId").longValue();
        }
    }

    @Dado("que o residente {string} reportou uma avaria na trotinete {string}")
    public void residentReportedFault(String resident, String code) {
        residentReportsFault(resident, code, "Pneu furado");
        assertThat(lastResult).hasStatus(201);
    }

    @Então("a avaria fica registada num ticket de manutenção")
    public void faultRegisteredInATicket() {
        assertThat(lastResult).hasStatus(201);
        assertThat(jsonNumber("$.ticketId").longValue()).isPositive();
        assertThat(this.<String>json("$.scooterStatus")).isEqualTo("MAINTENANCE");
    }

    /** US13: the deadline counts from the report (alocar.maintenance.ticket-deadline). */
    @Então("é aberto um ticket de manutenção com prazo de {int} horas")
    public void ticketOpenedWithDeadline(int hours) {
        faultRegisteredInATicket();
        Instant reportedAt = Instant.parse(json("$.reportedAt"));
        Instant deadline = Instant.parse(json("$.deadline"));
        assertThat(Duration.between(reportedAt, deadline)).isEqualTo(Duration.ofHours(hours));
    }

    @E("o franqueado vê o ticket da trotinete {string} nos tickets abertos")
    public void franchiseeSeesTicket(String code) {
        assertThat(openTicketCodes()).contains(code + suffix);
    }

    @E("o franqueado já não vê o ticket da trotinete {string} nos tickets abertos")
    public void franchiseeNoLongerSeesTicket(String code) {
        assertThat(openTicketCodes()).doesNotContain(code + suffix);
    }

    /** US13 (UC9): the technician closes the ticket of the last reported fault. */
    @Quando("o técnico repara a trotinete e fecha o ticket")
    public void technicianClosesTicket() {
        lastResult = mvc.post()
                .uri("/api/v1/maintenance-tickets/{id}/close", lastTicketId)
                .exchange();
    }

    @Dado("que o técnico fechou o ticket")
    public void technicianClosedTicket() {
        technicianClosesTicket();
        assertThat(lastResult).hasStatus(200);
    }

    private List<String> openTicketCodes() {
        MvcTestResult open = mvc.get()
                .uri("/api/v1/franchises/{id}/maintenance-tickets", franchise().getId())
                .exchange();
        assertThat(open).hasStatus(200);
        try {
            return JsonPath.read(open.getResponse().getContentAsString(), "$[*].scooterCode");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** US14: the franchisee of the scenario's city sets its rates. */
    @Quando("o franqueado define a tarifa de {int} cêntimos por minuto e a coima de {int} cêntimos por minuto")
    public void franchiseeDefinesTariff(int rateCents, int fineCents) {
        lastResult = mvc.put()
                .uri("/api/v1/franchises/{id}/tariff", franchise().getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"ratePerMinuteCents\": %d, \"finePerLateMinuteCents\": %d}"
                        .formatted(rateCents, fineCents))
                .exchange();
    }

    @Dado("que o franqueado definiu a tarifa de {int} cêntimos por minuto e a coima de {int} cêntimos por minuto")
    public void franchiseeDefinedTariff(int rateCents, int fineCents) {
        franchiseeDefinesTariff(rateCents, fineCents);
        assertThat(lastResult).hasStatus(200);
    }

    @Então("os valores são recusados")
    public void valuesRefused() {
        assertThat(lastResult).hasStatus(400);
    }

    @E("a tarifa continua em {int} cêntimos por minuto e a coima em {int} cêntimos por minuto")
    public void tariffIs(int rateCents, int fineCents) {
        lastResult = mvc.get()
                .uri("/api/v1/franchises/{id}/tariff", franchise().getId())
                .exchange();
        assertThat(lastResult).hasStatus(200);
        assertThat(jsonNumber("$.ratePerMinuteCents").longValue()).isEqualTo(rateCents);
        assertThat(jsonNumber("$.finePerLateMinuteCents").longValue()).isEqualTo(fineCents);
    }

    @Então("a utilização começa com fim previsto às {hora}")
    public void useStartsWithExpectedEnd(LocalTime expectedEnd) {
        assertThat(lastResult).hasStatus(201);
        Instant expected = ZonedDateTime.of(2026, 11, 23, expectedEnd.getHour(), expectedEnd.getMinute(), 0, 0,
                        ZoneId.of("Europe/Lisbon"))
                .toInstant();
        assertThat(this.<String>json("$.expectedEndAt")).isEqualTo(expected.toString());
    }

    @E("o residente pagou {euros}")
    public void residentPaid(long cents) {
        assertThat(jsonNumber("$.amountPaidCents").longValue()).isEqualTo(cents);
    }

    @E("a trotinete {string} fica {estado}")
    public void scooterStatus(String code, ScooterStatus status) {
        assertThat(scooters.findById(scooterByCode.get(code).getId()))
                .get()
                .extracting(Scooter::getStatus)
                .isEqualTo(status);
    }

    @Então("o pedido é aceite")
    public void requestAccepted() {
        assertThat(lastResult).hasStatus2xxSuccessful();
    }

    @Então("o pedido é recusado pela {word}")
    public void requestRefusedBy(String rule) {
        assertThat(lastResult).hasStatus(409);
        assertThat(this.<String>json("$.rule")).isEqualTo(rule);
    }

    @Então("a utilização termina com {int} minutos de atraso e coima de {euros}")
    public void useEndsWithFine(int lateMinutes, long fineCents) {
        assertThat(lastResult).hasStatus(200);
        assertThat(jsonNumber("$.lateMinutes").intValue()).isEqualTo(lateMinutes);
        assertThat(jsonNumber("$.fineCents").longValue()).isEqualTo(fineCents);
    }

    @Quando("o residente {string} consulta o histórico de utilizações")
    public void residentListsUses(String resident) {
        lastResult = mvc.get()
                .uri("/api/v1/residents/{id}/uses", residentByName.get(resident).getId())
                .exchange();
    }

    @Quando("o residente {string} consulta os pagamentos")
    public void residentListsPayments(String resident) {
        lastResult = mvc.get()
                .uri("/api/v1/residents/{id}/payments", residentByName.get(resident).getId())
                .exchange();
    }

    @Então("vê as utilizações:")
    public void seesUses(List<Map<String, String>> expected) {
        assertThat(lastResult).hasStatus(200);
        List<Map<String, Object>> uses = json("$");
        assertThat(uses).hasSameSizeAs(expected);
        for (int i = 0; i < expected.size(); i++) {
            Map<String, String> row = expected.get(i);
            Map<String, Object> use = uses.get(i);
            assertThat(use.get("scooterCode")).isEqualTo(row.get("trotinete") + suffix);
            assertThat(use.get("active")).isEqualTo("em curso".equals(row.get("estado")));
            assertThat(((Number) use.get("amountPaidCents")).longValue())
                    .isEqualTo(ParameterTypes.cents(row.get("pago")));
            assertThat(use.get("fineCents") == null ? null : ((Number) use.get("fineCents")).longValue())
                    .isEqualTo(row.get("coima") == null ? null : ParameterTypes.cents(row.get("coima")));
        }
    }

    @Então("vê os pagamentos:")
    public void seesPayments(List<Map<String, String>> expected) {
        assertThat(lastResult).hasStatus(200);
        List<Map<String, Object>> payments = json("$");
        assertThat(payments).hasSameSizeAs(expected);
        for (int i = 0; i < expected.size(); i++) {
            Map<String, String> row = expected.get(i);
            Map<String, Object> payment = payments.get(i);
            assertThat(payment.get("kind")).isEqualTo("coima".equals(row.get("tipo")) ? "FINE" : "USE");
            assertThat(payment.get("scooterCode")).isEqualTo(row.get("trotinete") + suffix);
            assertThat(((Number) payment.get("amountCents")).longValue())
                    .isEqualTo(ParameterTypes.cents(row.get("valor")));
            assertThat(payment.get("status")).isEqualTo("pago".equals(row.get("estado")) ? "PAID" : "DECLINED");
        }
    }

    /** Lets other steps of the same scenario (e.g. {@link HubHoursSteps}) reach the hubs created here. */
    Long hubIdOf(String hub) {
        return hubByName.get(hub).getId();
    }

    /** Lets other steps of the same scenario (e.g. {@link TelemetrySteps}) reach a scooter created here. */
    Scooter scooterOf(String code) {
        return scooterByCode.get(code);
    }

    /** Lets other steps of the same scenario reach the use a resident started here. */
    Long activeUseOf(String resident) {
        return activeUseByResident.get(resident);
    }

    /** Lets other steps of the same scenario (e.g. {@link IndicatorsSteps}) reach its franchise. */
    Long franchiseId() {
        return franchise().getId();
    }

    /** The name a residence of this scenario has in the database (with the scenario's suffix). */
    String subfleetNameOf(String residence) {
        return subfleetByName.get(residence).getName();
    }

    /** "Tiago" in scenario 7 gets tiago.7@exemplo.pt, so accounts never clash between scenarios. */
    private String emailOf(String name) {
        return name.toLowerCase().replace(' ', '.') + "." + suffix.replace(" #", "") + "@exemplo.pt";
    }

    private Number jsonNumber(String path) {
        return json(path);
    }

    private <T> T json(String path) {
        try {
            return JsonPath.read(lastResult.getResponse().getContentAsString(), path);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** One franchise per scenario; registering franchises is US16, so it is saved directly. */
    private Franchise franchise() {
        if (franchise == null) {
            franchise = franchises.save(new Franchise("Cidade das utilizações" + suffix));
        }
        return franchise;
    }
}
