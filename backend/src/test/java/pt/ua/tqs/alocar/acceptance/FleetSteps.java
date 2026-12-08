package pt.ua.tqs.alocar.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.domain.ScooterStatus;

/**
 * Steps for US11 (the franchisee registers hubs and scooters and transfers scooters between the
 * subfleets of the city). Franchises and subfleets come from {@link SubfleetSteps} (same scenario,
 * unique per scenario); everything else goes through the REST API, signed by the franchisee of the
 * subfleet's city (BR12), except putting a scooter in use or in maintenance, which other stories do.
 */
public class FleetSteps {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SubfleetSteps subfleets;

    private final Map<String, Long> hubIdByName = new HashMap<>();
    private final Map<String, String> subfleetByHub = new HashMap<>();
    private final Map<String, List<Long>> scootersByHub = new HashMap<>();
    private Long lastScooterId;
    private String lastScooterHub;
    private MvcTestResult lastResult;

    @Quando("o franqueado regista o hub {string} com capacidade {int} na subfrota {string}")
    public void registerHub(String hub, int capacity, String subfleet) {
        lastResult = mvc.post()
                .uri("/api/v1/subfleets/{subfleetId}/hubs", subfleets.subfleetIdOf(subfleet))
                .header(HttpHeaders.AUTHORIZATION, subfleets.franchiseeAuthorizationOfSubfleet(subfleet))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"%s\", \"block\": \"Entrada\", \"capacity\": %d}".formatted(hub, capacity))
                .exchange();
        if (lastResult.getResponse().getStatus() == 201) {
            hubIdByName.put(hub, json(lastResult, "$.id", Number.class).longValue());
            subfleetByHub.put(hub, subfleet);
        }
    }

    @Dado("que o franqueado registou o hub {string} com capacidade {int} na subfrota {string}")
    public void hubRegistered(String hub, int capacity, String subfleet) {
        registerHub(hub, capacity, subfleet);
        assertThat(lastResult).hasStatus(201);
    }

    @Quando("o franqueado adiciona uma trotinete ao hub {string}")
    public void addScooter(String hub) {
        lastResult = mvc.post()
                .uri("/api/v1/hubs/{hubId}/scooters", hubIdByName.get(hub))
                .header(HttpHeaders.AUTHORIZATION, franchiseeAuthorizationOfHub(hub))
                .exchange();
        if (lastResult.getResponse().getStatus() == 201) {
            lastScooterId = json(lastResult, "$.id", Number.class).longValue();
            scootersByHub.computeIfAbsent(hub, h -> new ArrayList<>()).add(lastScooterId);
        }
    }

    @Dado("que o hub {string} tem {int} trotinete(s)")
    public void hubHasScooters(String hub, int count) {
        for (int i = 0; i < count; i++) {
            addScooter(hub);
            assertThat(lastResult).hasStatus(201);
        }
    }

    /** Pick-up (US03) and maintenance (US12) belong to other stories, so the state is set directly. */
    @E("a trotinete do hub {string} está {estado}")
    public void scooterOfHubIs(String hub, ScooterStatus status) {
        jdbc.update("UPDATE scooters SET status = ? WHERE id = ?", status.name(), firstScooterOf(hub));
    }

    @Quando("o franqueado transfere a trotinete do hub {string} para o hub {string}")
    public void transfer(String from, String to) {
        lastScooterId = firstScooterOf(from);
        lastScooterHub = from;
        lastResult = mvc.post()
                .uri("/api/v1/scooters/{scooterId}/transfers", lastScooterId)
                .header(HttpHeaders.AUTHORIZATION, franchiseeAuthorizationOfHub(from))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"hubId\": %d}".formatted(hubIdByName.get(to)))
                .exchange();
    }

    @Então("o hub {string} aparece na subfrota {string} com {int} trotinete(s)")
    public void hubListedWithScooters(String hub, String subfleet, int count) {
        List<Map<String, Object>> found = JsonPath.read(hubsOf(subfleet), "$[?(@.name == '" + hub + "')]");
        assertThat(found).hasSize(1);
        assertThat((List<?>) found.getFirst().get("scooters")).hasSize(count);
    }

    @E("o hub {string} está sempre aberto")
    public void hubAlwaysOpen(String hub) {
        List<Map<String, Object>> found =
                JsonPath.read(hubsOf(subfleetByHub.get(hub)), "$[?(@.name == '" + hub + "')]");
        assertThat(found.getFirst().get("openingTime")).isNull();
        assertThat((List<?>) found.getFirst().get("openDays")).hasSize(7);
    }

    @E("a trotinete adicionada fica disponível com um código gerado pelo sistema")
    public void addedScooterAvailableWithCode() {
        assertThat(lastResult).hasStatus(201);
        assertThat(json(lastResult, "$.status", String.class)).isEqualTo("AVAILABLE");
        assertThat(json(lastResult, "$.code", String.class)).matches("TR-\\d{3,}");
    }

    @Então("o pedido do franqueado é recusado com o motivo {word}")
    public void refusedWith(String rule) {
        assertThat(lastResult).hasStatus(409);
        assertThat(json(lastResult, "$.rule", String.class)).isEqualTo(rule);
    }

    @Então("a transferência é recusada por falta de permissão")
    public void transferRefusedForbidden() {
        assertThat(lastResult).hasStatus(403);
    }

    @E("o histórico da trotinete mostra a transferência do hub {string} para o hub {string}")
    public void historyShowsTransfer(String from, String to) {
        String history = transfersOf(lastScooterId);
        assertThat(JsonPath.<List<String>>read(history, "$[*].fromHubName")).containsExactly(from);
        assertThat(JsonPath.<List<String>>read(history, "$[*].toHubName")).containsExactly(to);
    }

    @E("o histórico da trotinete está vazio")
    public void historyIsEmpty() {
        assertThat(JsonPath.<List<Object>>read(transfersOf(lastScooterId), "$")).isEmpty();
    }

    /** BR12: the franchisee of the city of the hub's subfleet. */
    private String franchiseeAuthorizationOfHub(String hub) {
        return subfleets.franchiseeAuthorizationOfSubfleet(subfleetByHub.get(hub));
    }

    private Long firstScooterOf(String hub) {
        return scootersByHub.get(hub).getFirst();
    }

    private String hubsOf(String subfleet) {
        MvcTestResult result = mvc.get()
                .uri("/api/v1/subfleets/{subfleetId}/hubs", subfleets.subfleetIdOf(subfleet))
                .header(HttpHeaders.AUTHORIZATION, subfleets.franchiseeAuthorizationOfSubfleet(subfleet))
                .exchange();
        assertThat(result).hasStatus(200);
        return content(result);
    }

    private String transfersOf(Long scooterId) {
        MvcTestResult result = mvc.get()
                .uri("/api/v1/scooters/{scooterId}/transfers", scooterId)
                .header(HttpHeaders.AUTHORIZATION, franchiseeAuthorizationOfHub(lastScooterHub))
                .exchange();
        assertThat(result).hasStatus(200);
        return content(result);
    }

    private static <T> T json(MvcTestResult result, String path, Class<T> type) {
        return type.cast(JsonPath.read(content(result), path));
    }

    private static String content(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
