package pt.ua.tqs.alocar.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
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
 * Steps for US17 (the franchisor compares the franchises of the network). Each scenario saves its own
 * cities, with a suffix so they stay unique («Serra Azulada (rede #3)»); the network also has the seed
 * franchises and those of other scenarios, so only the scenario's cities are compared. Pick-ups and
 * indicators go through the REST API with the token of who makes the request (BR12).
 */
public class NetworkSteps {

    private static final AtomicInteger SCENARIO = new AtomicInteger();

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private MutableClock clock;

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
    private final List<String> cities = new ArrayList<>();
    private MvcTestResult lastResult;

    @Dado("a franquia {string} com a residência {string}, onde {int} residente(s) levanta(m) uma trotinete por {int} minutos")
    public void franchiseWithPickUps(String city, String residence, int residentCount, int minutes) {
        Franchise franchise = franchise(city);
        Subfleet subfleet = subfleets.save(new Subfleet(franchise, residence));
        Hub hub = hubs.save(new Hub("Hub " + residence + " (rede #" + scenario + ")", "-", 10, subfleet, null, null));
        for (int i = 1; i <= residentCount; i++) {
            Scooter scooter =
                    scooters.save(new Scooter("REDE-" + franchise.getId() + "-" + i, hub, ScooterStatus.AVAILABLE));
            Resident resident = residents.save(new Resident(
                    "Residente " + i, "residente." + i + ".rede." + franchise.getId() + "@exemplo.pt", subfleet));
            assertThat(pickUp(resident, scooter, minutes)).hasStatus(201);
        }
    }

    @Dado("a franquia {string} ainda sem residências")
    public void franchiseWithoutResidences(String city) {
        franchise(city);
    }

    @Quando("o franqueador consulta os indicadores da rede")
    public void franchisorConsultsTheNetwork() {
        lastResult = network(tokens.franchisor());
    }

    @Quando("o franqueado de {string} consulta os indicadores da rede")
    public void franchiseeConsultsTheNetwork(String city) {
        assertThat(city).isEqualTo("Vale da Ria"); // the demonstration franchisee
        lastResult = network(tokens.franchisee());
    }

    @Então("vê as franquias lado a lado:")
    public void seesTheFranchisesSideBySide(List<Map<String, String>> expected) {
        assertThat(lastResult).hasStatus(200);
        List<Map<String, Object>> rows = read(lastResult, "$.franchises");
        assertThat(rows.stream()
                        .filter(row -> cities.contains((String) row.get("city")))
                        .map(this::asTableRow)
                        .toList())
                .isEqualTo(expected);
    }

    @Então("a rede não lhe é mostrada por falta de permissão")
    public void networkRefusedForbidden() {
        assertThat(lastResult).hasStatus(403);
    }

    @E("os indicadores de {string} também lhe são recusados")
    public void otherFranchiseIndicatorsRefused(String city) {
        Franchise other = franchises.findAllByOrderByCityAsc().stream()
                .filter(franchise -> franchise.getCity().equals(city))
                .findFirst()
                .orElseThrow();
        assertThat(mvc.get()
                        .uri("/api/v1/franchises/{id}/indicators", other.getId())
                        .header(HttpHeaders.AUTHORIZATION, tokens.franchisee())
                        .exchange())
                .hasStatus(403);
    }

    private Franchise franchise(String city) {
        Franchise franchise = franchises.save(new Franchise(unique(city)));
        cities.add(franchise.getCity());
        return franchise;
    }

    /** BR12: the pick-up is made with the resident's own token (account created directly). */
    private MvcTestResult pickUp(Resident resident, Scooter scooter, int minutes) {
        Account account =
                accounts.save(Account.resident(resident.getId(), resident.getEmail(), null, clock.instant()));
        return mvc.post()
                .uri("/api/v1/uses")
                .header(HttpHeaders.AUTHORIZATION, tokens.forAccount(account))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"scooterId\": %d, \"durationMinutes\": %d}".formatted(scooter.getId(), minutes))
                .exchange();
    }

    private MvcTestResult network(String authorization) {
        return mvc.get()
                .uri("/api/v1/network/indicators")
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .exchange();
    }

    /** The row of the API answer written as in the feature file (city without the suffix, 3,00 €). */
    private Map<String, String> asTableRow(Map<String, Object> row) {
        Map<String, String> table = new LinkedHashMap<>();
        table.put("franquia", ((String) row.get("city")).replace(suffix(), ""));
        table.put("subfrotas", String.valueOf(number(row, "subfleets")));
        table.put("trotinetes", String.valueOf(number(row, "scooters")));
        table.put("utilizações", String.valueOf(number(row, "uses")));
        table.put("minutos", String.valueOf(number(row, "usedMinutes")));
        table.put("receita", euros(number(row, "revenueCents")));
        table.put("coimas pagas", euros(number(row, "finesPaidCents")));
        table.put("coimas em dívida", euros(number(row, "finesOwedCents")));
        table.put("recusados", String.valueOf(number(row, "refusedForLackOfScooters")));
        return table;
    }

    private String unique(String city) {
        return city + suffix();
    }

    private String suffix() {
        return " (rede #" + scenario + ")";
    }

    private static String euros(long cents) {
        return "%d,%02d €".formatted(cents / 100, cents % 100);
    }

    private static long number(Map<String, Object> row, String field) {
        return ((Number) row.get(field)).longValue();
    }

    private static <T> T read(MvcTestResult result, String path) {
        try {
            return JsonPath.read(result.getResponse().getContentAsString(), path);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
