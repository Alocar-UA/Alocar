package pt.ua.tqs.alocar.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import java.time.LocalTime;
import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.application.DockingService;
import pt.ua.tqs.alocar.application.LostSignalJob;
import pt.ua.tqs.alocar.application.TelemetryService;
import pt.ua.tqs.alocar.domain.GeoPoint;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;

/**
 * US12 (BR9, BR10 revised, BR12): the live map, its alerts and the scooters not returned, through the
 * REST API with the franchisee's and the manager's tokens. Readings go through the telemetry service, as
 * the MQTT adapter does, at the scenario's clock; each is a number of metres north of the hub. The
 * residence, hub, scooters, residents and accounts come from {@link UseSteps} (same scenario).
 */
public class LiveMapSteps {

    /** Where the scenario's hub is placed on the map. */
    private static final GeoPoint HUB = new GeoPoint(40.6310, -8.6590);
    /** Metres in one degree of latitude, on the sphere {@link GeoPoint} measures on. */
    private static final double METERS_PER_DEGREE = 6_371_000 * Math.PI / 180;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TelemetryService telemetry;

    @Autowired
    private DockingService docking;

    @Autowired
    private LostSignalJob lostSignalJob;

    @Autowired
    private HubRepository hubs;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private UseSteps uses;

    private MvcTestResult lastResult;

    @Dado("o hub {string} está no mapa")
    public void hubIsOnTheMap(String name) {
        Hub hub = uses.hubOf(name);
        hub.locateAt(HUB);
        hubs.save(hub);
    }

    // --- readings ---

    @Quando("a trotinete {string} envia uma leitura a {int} metros do hub a {int} km\\/h")
    public void scooterSendsReading(String code, int meters, int speedKmh) {
        record(code, meters, speedKmh);
    }

    @Dado("que a trotinete {string} enviou uma leitura a {int} metros do hub")
    public void scooterSentReadingAway(String code, int meters) {
        assertThat(record(code, meters, 0)).isTrue();
    }

    @Dado("que a trotinete {string} enviou uma leitura a {int} km\\/h")
    public void scooterSentReadingAtSpeed(String code, int speedKmh) {
        assertThat(record(code, 0, speedKmh)).isTrue();
    }

    @Quando("passam {int} segundos")
    public void secondsGoBy(int seconds) {
        clock.advanceSeconds(seconds);
    }

    // --- the lock and the signal (US04) ---

    @Dado("que a trotinete {string} foi destrancada às {hora}")
    public void scooterWasUnlocked(String code, LocalTime time) {
        lockReading(code, time, null);
    }

    @Dado("que a última leitura da trotinete {string} foi às {hora}")
    public void scooterSentItsLastReading(String code, LocalTime time) {
        lockReading(code, time, null);
    }

    @Quando("a trotinete {string} continua trancada no hub {string} às {hora}")
    public void scooterIsStillLocked(String code, String hub, LocalTime time) {
        lockReading(code, time, hub);
    }

    /** Another scooter goes on sending a reading every 5 s (BR9), so the app is still hearing the fleet. */
    @Quando("passam {int} minutos em que só a trotinete {string} não dá sinal")
    public void minutesWithoutSignalOf(int minutes, String code) {
        for (int seconds = 0; seconds < minutes * 60; seconds += 5) {
            clock.advanceSeconds(5);
            docking.onReading("outra que não " + code, clock.instant(), false, null);
        }
        lostSignalJob.endUsesWithoutSignal();
    }

    @Quando("passam {int} minutos sem sinal de nenhuma trotinete")
    public void minutesWithoutAnySignal(int minutes) {
        clock.advanceMinutes(minutes);
        lostSignalJob.endUsesWithoutSignal();
    }

    private void lockReading(String code, LocalTime time, String dockedAt) {
        uses.timeIs(time);
        docking.onReading(uses.scooterOf(code).getCode(), clock.instant(), dockedAt != null, dockedAt);
    }

    // --- the map ---

    @Então("o franqueado vê a trotinete {string} no mapa a {int} metros do hub")
    public void franchiseeSeesScooterOnMap(String code, int meters) {
        assertOnMap(get("/api/v1/franchises/{id}/scooter-positions", uses.franchiseId(), franchisee()), code, meters);
    }

    @E("o gestor da residência {string} vê a trotinete {string} no mapa a {int} metros do hub")
    public void managerSeesScooterOnMap(String residence, String code, int meters) {
        assertOnMap(
                get("/api/v1/subfleets/{id}/scooter-positions", uses.subfleetIdOf(residence), manager(residence)),
                code,
                meters);
    }

    // --- alerts ---

    @Então("o franqueado não vê alertas da trotinete {string}")
    public void franchiseeSeesNoAlerts(String code) {
        assertThat(alertKindsOf(franchiseAlerts(), code)).isEmpty();
    }

    @E("o franqueado vê um alerta de possível roubo da trotinete {string}")
    public void franchiseeSeesTheftAlert(String code) {
        assertThat(alertKindsOf(franchiseAlerts(), code)).containsExactly("THEFT");
    }

    @Então("o franqueado vê um alerta de excesso de velocidade da trotinete {string}")
    public void franchiseeSeesSpeedingAlert(String code) {
        assertThat(alertKindsOf(franchiseAlerts(), code)).containsExactly("SPEEDING");
    }

    @E("o gestor da residência {string} vê um alerta de possível roubo da trotinete {string}")
    public void managerSeesTheftAlert(String residence, String code) {
        MvcTestResult alerts =
                get("/api/v1/subfleets/{id}/alerts", uses.subfleetIdOf(residence), manager(residence));
        assertThat(alertKindsOf(alerts, code)).containsExactly("THEFT");
    }

    @Então("o percurso do alerta da trotinete {string} tem {int} leituras")
    public void routeHasReadings(String code, int count) {
        MvcTestResult route = get("/api/v1/alerts/{id}/route", alertOf(code, "THEFT"), franchisee());
        assertThat(route).hasStatus(200);
        assertThat(this.<List<Object>>json(route, "$")).hasSize(count);
    }

    @Quando("o franqueado marca a trotinete {string} como recuperada")
    public void franchiseeRecovers(String code) {
        act(post("/api/v1/alerts/{id}/recovery", alertOf(code, "THEFT"), franchisee()));
        assertThat(lastResult).hasStatus(200);
    }

    @Quando("o franqueado marca a trotinete {string} como perdida")
    public void franchiseeLoses(String code) {
        act(post("/api/v1/alerts/{id}/loss", alertOf(code, "THEFT"), franchisee()));
        assertThat(lastResult).hasStatus(200);
    }

    @Quando("o franqueado abre um ticket a partir do alerta da trotinete {string}")
    public void franchiseeOpensTicket(String code) {
        act(post("/api/v1/alerts/{id}/ticket", alertOf(code, "SPEEDING"), franchisee()));
        assertThat(lastResult).hasStatus(201);
    }

    @Quando("o gestor da residência {string} tenta marcar a trotinete {string} como recuperada")
    public void managerTriesToRecover(String residence, String code) {
        act(post("/api/v1/alerts/{id}/recovery", alertOf(code, "THEFT"), manager(residence)));
    }

    @Quando("o gestor da residência {string} pede o percurso do alerta da trotinete {string}")
    public void managerAsksForRoute(String residence, String code) {
        act(get("/api/v1/alerts/{id}/route", alertOf(code, "THEFT"), manager(residence)));
    }

    @Quando("o franqueado de outra cidade pede o percurso do alerta da trotinete {string}")
    public void otherFranchiseeAsksForRoute(String code) {
        act(get("/api/v1/alerts/{id}/route", alertOf(code, "THEFT"), uses.otherFranchiseeAuthorization()));
    }

    @Então("a ação é recusada por falta de permissão")
    public void actionForbidden() {
        assertThat(lastResult).hasStatus(403);
    }

    // --- scooters not returned («proposta») ---

    @Quando("passam {int} horas depois do fim previsto")
    public void hoursAfterExpectedEnd(int hours) {
        hoursAndMinutesAfterExpectedEnd(hours, 0);
    }

    @Quando("passam {int} horas e {int} minutos depois do fim previsto")
    public void hoursAndMinutesAfterExpectedEnd(int hours, int minutes) {
        Instant expectedEnd = jdbc.queryForObject(
                "SELECT expected_end_at FROM uses WHERE id = ?", Instant.class, uses.lastStartedUse());
        Instant target = expectedEnd.plus(Duration.ofHours(hours).plusMinutes(minutes));
        clock.advanceMinutes(Duration.between(clock.instant(), target).toMinutes());
    }

    @Quando("passam {int} dias")
    public void daysGoBy(int days) {
        clock.advanceMinutes(Duration.ofDays(days).toMinutes());
    }

    @Quando("passam {int} dias e {int} minuto(s)")
    public void daysAndMinutesGoBy(int days, int minutes) {
        clock.advanceMinutes(Duration.ofDays(days).toMinutes() + minutes);
    }

    @E("o franqueado dá como perdida a trotinete {string} do residente {string}")
    public void franchiseeDeclaresLost(String code, String resident) {
        act(post("/api/v1/uses/{id}/loss", useOf(code, resident), franchisee()));
    }

    @E("o gestor da residência {string} tenta dar como perdida a trotinete {string} do residente {string}")
    public void managerTriesToDeclareLost(String residence, String code, String resident) {
        act(post("/api/v1/uses/{id}/loss", useOf(code, resident), manager(residence)));
    }

    @Dado("que a trotinete {string} do residente {string} foi dada como perdida ao fim de {int} horas")
    public void scooterWasDeclaredLost(String code, String resident, int hours) {
        hoursAfterExpectedEnd(hours);
        franchiseeDeclaresLost(code, resident);
        assertThat(lastResult).hasStatus(200);
    }

    @E("o franqueado perdoa a coima por perda da trotinete {string} do residente {string}")
    public void franchiseeWaivesLossFine(String code, String resident) {
        act(post("/api/v1/uses/{id}/loss-waiver", useOf(code, resident), franchisee()));
    }

    /** SCRUM-1019: the other scooters take every place of the hub (a replacement took the lost one's). */
    @E("que o hub da trotinete {string} ficou cheio")
    public void hubOfScooterIsFull(String code) {
        long hub = hubIdOf(code);
        jdbc.update(
                "UPDATE hubs SET capacity = (SELECT count(*) FROM scooters WHERE hub_id = ? AND status <> 'RETIRED')"
                        + " WHERE id = ?",
                hub,
                hub);
    }

    @Quando("o hub da trotinete {string} fica com um lugar livre")
    public void hubOfScooterHasAPlace(String code) {
        jdbc.update("UPDATE hubs SET capacity = capacity + 1 WHERE id = ?", hubIdOf(code));
    }

    @E("o franqueado põe de volta no hub a trotinete {string} do residente {string}")
    public void franchiseePutsLostScooterBack(String code, String resident) {
        act(post("/api/v1/uses/{id}/lost-scooter-return", useOf(code, resident), franchisee()));
    }

    @Então("o franqueado vê a trotinete {string} como não devolvida")
    public void franchiseeSeesNotReturned(String code) {
        assertNotReturned(get("/api/v1/franchises/{id}/overdue-uses", uses.franchiseId(), franchisee()), code);
    }

    @E("o gestor da residência {string} vê a trotinete {string} como não devolvida")
    public void managerSeesNotReturned(String residence, String code) {
        assertNotReturned(
                get("/api/v1/subfleets/{id}/overdue-uses", uses.subfleetIdOf(residence), manager(residence)), code);
    }

    @E("o residente {string} pagou a coima por atraso de {euros} e a coima por perda de {euros}")
    public void residentPaidFines(String resident, long lateFineCents, long lossFineCents) {
        Long use = uses.activeUseOf(resident);
        assertThat(payment(use, "FINE")).isEqualTo("PAID " + lateFineCents);
        assertThat(payment(use, "LOSS")).isEqualTo("PAID " + lossFineCents);
    }

    @E("a coima por perda do residente {string} foi devolvida")
    public void lossFineRefunded(String resident) {
        assertThat(payment(uses.activeUseOf(resident), "LOSS")).startsWith("REFUNDED ");
    }

    // --- helpers ---

    private long hubIdOf(String scooterCode) {
        return jdbc.queryForObject(
                "SELECT hub_id FROM scooters WHERE id = ?", Long.class, uses.scooterOf(scooterCode).getId());
    }

    /** A reading at the scenario's clock, that many metres north of the hub. */
    private boolean record(String code, int meters, double speedKmh) {
        return telemetry.record(
                uses.scooterOf(code).getCode(),
                clock.instant(),
                HUB.latitude() + meters / METERS_PER_DEGREE,
                HUB.longitude(),
                speedKmh);
    }

    private void assertOnMap(MvcTestResult map, String code, int meters) {
        assertThat(map).hasStatus(200);
        List<Map<String, Object>> found = json(map, "$[?(@.scooterCode == '%s')]".formatted(dbCode(code)));
        assertThat(found).hasSize(1);
        GeoPoint at = new GeoPoint(
                ((Number) found.get(0).get("latitude")).doubleValue(),
                ((Number) found.get(0).get("longitude")).doubleValue());
        assertThat(HUB.distanceMetersTo(at)).isCloseTo(meters, within(0.5));
    }

    private void assertNotReturned(MvcTestResult overdue, String code) {
        assertThat(overdue).hasStatus(200);
        List<Object> lostAt = json(overdue, "$[?(@.scooterCode == '%s')].lostAt".formatted(dbCode(code)));
        assertThat(lostAt).containsExactly((Object) null);
    }

    private MvcTestResult franchiseAlerts() {
        return get("/api/v1/franchises/{id}/alerts", uses.franchiseId(), franchisee());
    }

    private List<String> alertKindsOf(MvcTestResult alerts, String code) {
        assertThat(alerts).hasStatus(200);
        return json(alerts, "$[?(@.scooterCode == '%s')].kind".formatted(dbCode(code)));
    }

    /** The id of the open alert of that kind for the scooter, as the franchisee lists it. */
    private long alertOf(String code, String kind) {
        List<Integer> ids = json(
                franchiseAlerts(), "$[?(@.scooterCode == '%s' && @.kind == '%s')].id".formatted(dbCode(code), kind));
        assertThat(ids).hasSize(1);
        return ids.get(0);
    }

    /** The use the resident started in this scenario, which has that scooter. */
    private long useOf(String code, String resident) {
        Long use = uses.activeUseOf(resident);
        assertThat(jdbc.queryForObject("SELECT scooter_id FROM uses WHERE id = ?", Long.class, use))
                .isEqualTo(uses.scooterOf(code).getId());
        return use;
    }

    private String payment(Long useId, String kind) {
        return jdbc.queryForObject(
                "SELECT status || ' ' || amount_cents FROM payments WHERE use_id = ? AND kind = ?",
                String.class,
                useId,
                kind);
    }

    /** Records the answer for this class and for «o pedido é aceite» / «recusado pela …» of UseSteps. */
    private void act(MvcTestResult result) {
        lastResult = result;
        uses.lastResult(result);
    }

    private String dbCode(String code) {
        return uses.scooterOf(code).getCode();
    }

    private String franchisee() {
        return uses.franchiseeAuthorization();
    }

    private String manager(String residence) {
        return uses.managerAuthorizationOf(residence);
    }

    private MvcTestResult get(String uri, Object id, String authorization) {
        return mvc.get().uri(uri, id).header(HttpHeaders.AUTHORIZATION, authorization).exchange();
    }

    private MvcTestResult post(String uri, Object id, String authorization) {
        return mvc.post().uri(uri, id).header(HttpHeaders.AUTHORIZATION, authorization).exchange();
    }

    private <T> T json(MvcTestResult result, String path) {
        try {
            return JsonPath.read(result.getResponse().getContentAsString(), path);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
