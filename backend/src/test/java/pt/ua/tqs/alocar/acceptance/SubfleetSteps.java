package pt.ua.tqs.alocar.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import java.io.UnsupportedEncodingException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Steps for US10 (create a subfleet and manage its join link). Franchises are inserted directly,
 * because registering a franchise is US16; everything else goes through the REST API. City names
 * and emails get a unique suffix per scenario, so scenarios do not depend on each other.
 */
public class SubfleetSteps {

    private static final AtomicInteger SCENARIO = new AtomicInteger();

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final int scenario = SCENARIO.incrementAndGet();
    private final Map<String, Long> franchiseIdByCity = new HashMap<>();
    private final Map<String, Long> subfleetIdByName = new HashMap<>();
    private final Map<String, String> cityBySubfleet = new HashMap<>();
    private final Map<String, String> joinTokenBySubfleet = new HashMap<>();
    private final Map<String, String> previousJoinTokenBySubfleet = new HashMap<>();
    private MvcTestResult lastResult;

    @Dado("a franquia de {string}")
    public void franchise(String city) {
        Long id = jdbc.queryForObject(
                "INSERT INTO franchises (city) VALUES (?) RETURNING id", Long.class, city + " #" + scenario);
        franchiseIdByCity.put(city, id);
    }

    @Quando("o franqueado de {string} cria a subfrota {string}")
    public void createSubfleet(String city, String name) {
        lastResult = mvc.post()
                .uri("/api/v1/franchises/{franchiseId}/subfleets", franchiseIdByCity.get(city))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"%s\"}".formatted(name))
                .exchange();
        if (lastResult.getResponse().getStatus() == 201) {
            subfleetIdByName.put(name, this.<Number>json("$.id").longValue());
            cityBySubfleet.put(name, city);
            joinTokenBySubfleet.put(name, json("$.joinToken"));
        }
    }

    @Dado("que o franqueado de {string} criou a subfrota {string}")
    public void subfleetCreated(String city, String name) {
        createSubfleet(city, name);
        assertThat(lastResult).hasStatus(201);
    }

    @Quando("o franqueado gera um link de adesão novo para a {string}")
    public void generateJoinLink(String subfleet) {
        lastResult = mvc.post()
                .uri("/api/v1/subfleets/{subfleetId}/join-link", subfleetIdByName.get(subfleet))
                .exchange();
        assertThat(lastResult).hasStatus(200);
        previousJoinTokenBySubfleet.put(subfleet, joinTokenBySubfleet.get(subfleet));
        joinTokenBySubfleet.put(subfleet, json("$.token"));
    }

    @Quando("o franqueado desativa o link de adesão da {string}")
    public void disableJoinLink(String subfleet) {
        lastResult = mvc.delete()
                .uri("/api/v1/subfleets/{subfleetId}/join-link", subfleetIdByName.get(subfleet))
                .exchange();
        assertThat(lastResult).hasStatus(204);
    }

    @Dado("que o franqueado desativou o link de adesão da {string}")
    public void joinLinkDisabled(String subfleet) {
        disableJoinLink(subfleet);
    }

    @Então("a subfrota {string} aparece nas subfrotas da franquia de {string}")
    public void subfleetListedInFranchise(String name, String city) {
        assertThat(lastResult).hasStatus(201);
        List<String> names = JsonPath.read(listSubfleets(city), "$[*].name");
        assertThat(names).contains(name);
    }

    @Então("a subfrota {string} fica com o link de adesão ativo")
    public void joinLinkActive(String subfleet) {
        assertThat(joinLinkActiveOf(subfleet)).isTrue();
    }

    @Então("a subfrota {string} fica com o link de adesão desativado")
    public void joinLinkInactive(String subfleet) {
        assertThat(joinLinkActiveOf(subfleet)).isFalse();
    }

    @Então("a subfrota não é criada porque o nome já existe na franquia")
    public void refusedBecauseNameTaken() {
        assertThat(lastResult).hasStatus(409);
        assertThat(lastResult).bodyJson().extractingPath("$.rule").isEqualTo("SUBFLEET_NAME_TAKEN");
    }

    @Então("a franquia de {string} tem uma só subfrota {string}")
    public void onlyOneSubfleetWithThatName(String city, String name) {
        List<String> names = JsonPath.read(listSubfleets(city), "$[*].name");
        assertThat(names).containsOnlyOnce(name);
    }

    @Então("{string} consegue criar conta pelo link da {string}")
    public void canSignUp(String name, String subfleet) {
        assertThat(signUp(name, joinTokenBySubfleet.get(subfleet))).hasStatus(201);
    }

    @Então("{string} não consegue criar conta pelo link da {string} porque está desativado")
    public void cannotSignUpBecauseDisabled(String name, String subfleet) {
        assertThat(signUp(name, joinTokenBySubfleet.get(subfleet))).hasStatus(410);
    }

    @Então("o link antigo da {string} deixa de existir")
    public void previousJoinLinkUnknown(String subfleet) {
        String previous = previousJoinTokenBySubfleet.get(subfleet);
        assertThat(previous).isNotEqualTo(joinTokenBySubfleet.get(subfleet));
        assertThat(signUp("Rui Costa", previous)).hasStatus(404);
    }

    /** Lets other steps of the same scenario (e.g. {@link FleetSteps}) reach the subfleets created here. */
    Long subfleetIdOf(String name) {
        return subfleetIdByName.get(name);
    }

    private boolean joinLinkActiveOf(String subfleet) {
        String filter = "$[?(@.id == " + subfleetIdByName.get(subfleet) + ")].joinLinkActive";
        List<Boolean> active = JsonPath.read(listSubfleets(cityBySubfleet.get(subfleet)), filter);
        assertThat(active).hasSize(1);
        return active.getFirst();
    }

    private String listSubfleets(String city) {
        MvcTestResult result = mvc.get()
                .uri("/api/v1/franchises/{franchiseId}/subfleets", franchiseIdByCity.get(city))
                .exchange();
        assertThat(result).hasStatus(200);
        return content(result);
    }

    private MvcTestResult signUp(String name, String joinToken) {
        String email = name.toLowerCase().replace(' ', '.') + "+us10-" + scenario + "@exemplo.pt";
        return mvc.post()
                .uri("/api/v1/residents")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"joinToken\": \"%s\", \"name\": \"%s\", \"email\": \"%s\", \"password\": \"%s\"}"
                        .formatted(joinToken, name, email, AccountSteps.PASSWORD))
                .exchange();
    }

    private <T> T json(String path) {
        return JsonPath.read(content(lastResult), path);
    }

    private static String content(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
