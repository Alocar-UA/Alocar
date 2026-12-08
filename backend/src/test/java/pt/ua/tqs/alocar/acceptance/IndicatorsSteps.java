package pt.ua.tqs.alocar.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import java.io.UnsupportedEncodingException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.TestTokens;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/**
 * Steps for US15 (the franchisee sees the use, revenue, fines and refused pick-ups of each subfleet of
 * the franchise). The residences, scooters, residents and uses come from {@link UseSteps} (same
 * scenario, one franchise per scenario); the other franchise of the BR12 scenarios is saved here.
 * Pick-ups and indicators go through the REST API, each with the token of who makes the request
 * (BR12): the residents', the franchisee of the scenario's city or the franchisee of the other city.
 */
public class IndicatorsSteps {

    private static final AtomicInteger SCENARIO = new AtomicInteger();

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private UseSteps uses;

    @Autowired
    private FranchiseRepository franchises;

    @Autowired
    private SubfleetRepository subfleets;

    @Autowired
    private HubRepository hubs;

    @Autowired
    private ScooterRepository scooters;

    @Autowired
    private ResidentRepository residents;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private TestTokens tokens;

    private final int scenario = SCENARIO.incrementAndGet();
    private MvcTestResult lastResult;
    private Long otherFranchiseId;
    private Account otherFranchisee;

    /** BR12: a second city whose only residence had one use and one refused pick-up today at 10:00. */
    @Dado("outra franquia com a residência {string}, onde hoje houve uma utilização e um pedido recusado")
    public void otherFranchiseWithAUseAndARefusal(String residence) {
        clock.setLocal(2026, 11, 23, 10, 0);
        Franchise franchise = otherFranchise();
        Subfleet subfleet = subfleets.save(new Subfleet(franchise, residence));
        Hub hub = hubs.save(new Hub("Hub da outra cidade #" + scenario, "-", 4, subfleet, null, null));
        Scooter scooter = scooters.save(new Scooter("OC-" + scenario, hub, ScooterStatus.AVAILABLE));
        Resident ines = residents.save(new Resident("Inês", "ines.outra." + scenario + "@exemplo.pt", subfleet));
        Resident rui = residents.save(new Resident("Rui", "rui.outra." + scenario + "@exemplo.pt", subfleet));

        assertThat(pickUp(ines, scooter)).hasStatus(201);
        assertThat(pickUp(rui, scooter)).hasStatus(409);
    }

    @Quando("o franqueado consulta os indicadores")
    public void franchiseeConsultsTheIndicators() {
        lastResult = indicatorsOf(uses.franchiseId(), uses.franchiseeAuthorization());
    }

    /** BR12: the franchisee of another city asks for the indicators of the scenario's city. */
    @Quando("o franqueado de outra cidade consulta os indicadores")
    public void otherFranchiseeConsultsTheIndicators() {
        otherFranchise();
        lastResult = indicatorsOf(uses.franchiseId(), tokens.forAccount(otherFranchisee));
    }

    @Então("os indicadores não são mostrados por falta de permissão")
    public void indicatorsRefusedForbidden() {
        assertThat(lastResult).hasStatus(403);
    }

    @Quando("o franqueado consulta os indicadores de {data} a {data}")
    public void franchiseeConsultsTheIndicatorsOf(LocalDate from, LocalDate to) {
        lastResult = mvc.get()
                .uri("/api/v1/franchises/{id}/indicators", uses.franchiseId())
                .header(HttpHeaders.AUTHORIZATION, uses.franchiseeAuthorization())
                .param("from", from.toString())
                .param("to", to.toString())
                .exchange();
    }

    @Então("vê os indicadores por subfrota:")
    public void seesTheIndicatorsBySubfleet(List<Map<String, String>> expected) {
        List<Map<String, String>> wanted = expected.stream()
                .map(row -> {
                    Map<String, String> withDatabaseName = new LinkedHashMap<>(row);
                    withDatabaseName.put("subfrota", uses.subfleetNameOf(row.get("subfrota")));
                    return withDatabaseName;
                })
                .toList();

        assertThat(subfleetRows(lastResult).stream().map(IndicatorsSteps::asTableRow).toList())
                .isEqualTo(wanted);
    }

    @Então("só vê as subfrotas:")
    public void seesOnlyTheSubfleets(List<String> residences) {
        assertThat(subfleetRows(lastResult))
                .extracting(row -> row.get("subfleetName"))
                .containsExactlyElementsOf(residences.stream().map(uses::subfleetNameOf).toList());
    }

    @E("a {string} tem {int} utilização/utilizações e {int} pedido/pedidos recusado/recusados por falta de trotinetes")
    public void subfleetHas(String residence, int useCount, int refused) {
        Map<String, Object> row = subfleetRows(lastResult).stream()
                .filter(r -> uses.subfleetNameOf(residence).equals(r.get("subfleetName")))
                .findFirst()
                .orElseThrow();
        assertThat(number(row, "uses")).isEqualTo(useCount);
        assertThat(number(row, "refusedForLackOfScooters")).isEqualTo(refused);
    }

    @E("o franqueado da outra franquia só vê a {string}, com {int} utilização/utilizações e {int} "
            + "pedido/pedidos recusado/recusados por falta de trotinetes")
    public void otherFranchiseeSeesOnly(String residence, int useCount, int refused) {
        List<Map<String, Object>> rows =
                subfleetRows(indicatorsOf(otherFranchiseId, tokens.forAccount(otherFranchisee)));

        assertThat(rows).extracting(row -> row.get("subfleetName")).containsExactly(residence);
        assertThat(number(rows.get(0), "uses")).isEqualTo(useCount);
        assertThat(number(rows.get(0), "refusedForLackOfScooters")).isEqualTo(refused);
    }

    /** The other city of the BR12 scenarios and its franchisee's account, saved once per scenario. */
    private Franchise otherFranchise() {
        if (otherFranchiseId == null) {
            Franchise franchise = franchises.save(new Franchise("Outra cidade (indicadores) #" + scenario));
            otherFranchiseId = franchise.getId();
            otherFranchisee = accounts.save(Account.invitedFranchisee(
                    otherFranchiseId, "franqueado.outra.us15." + scenario + "@exemplo.pt", clock.instant()));
        }
        return franchises.findById(otherFranchiseId).orElseThrow();
    }

    private MvcTestResult indicatorsOf(Long franchiseId, String authorization) {
        return mvc.get()
                .uri("/api/v1/franchises/{id}/indicators", franchiseId)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .exchange();
    }

    /** BR12: the pick-up is made with the resident's own token (account created directly). */
    private MvcTestResult pickUp(Resident resident, Scooter scooter) {
        Account account =
                accounts.save(Account.resident(resident.getId(), resident.getEmail(), null, clock.instant()));
        return mvc.post()
                .uri("/api/v1/uses")
                .header(HttpHeaders.AUTHORIZATION, tokens.forAccount(account))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"scooterId\": %d, \"durationMinutes\": 30}".formatted(scooter.getId()))
                .exchange();
    }

    /** The row of the API answer written as in the feature file (amounts as 3,00 €). */
    private static Map<String, String> asTableRow(Map<String, Object> row) {
        Map<String, String> table = new LinkedHashMap<>();
        table.put("subfrota", (String) row.get("subfleetName"));
        table.put("trotinetes", String.valueOf(number(row, "scooters")));
        table.put("utilizações", String.valueOf(number(row, "uses")));
        table.put("minutos", String.valueOf(number(row, "usedMinutes")));
        table.put("receita", euros(number(row, "revenueCents")));
        table.put("coimas pagas", euros(number(row, "finesPaidCents")));
        table.put("coimas em dívida", euros(number(row, "finesOwedCents")));
        table.put("recusados", String.valueOf(number(row, "refusedForLackOfScooters")));
        return table;
    }

    private static String euros(long cents) {
        return "%d,%02d €".formatted(cents / 100, cents % 100);
    }

    private static long number(Map<String, Object> row, String field) {
        return ((Number) row.get(field)).longValue();
    }

    private static List<Map<String, Object>> subfleetRows(MvcTestResult result) {
        assertThat(result).hasStatus(200);
        try {
            return JsonPath.read(result.getResponse().getContentAsString(), "$.subfleets");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
