package pt.ua.tqs.alocar.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Mas;
import java.io.UnsupportedEncodingException;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.TestTokens;

/**
 * Steps for BR12 (each role sees only its scope), on the seeded data and the demonstration accounts.
 * Every request goes through the REST API with the role's token; refused writes create nothing. Names
 * are looked up by their seeded (lowest) id, since other scenarios may reuse them elsewhere.
 */
public class AccessSteps {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestTokens tokens;

    private String authorization;

    @Dado("que entro como o residente {string}")
    public void logInAsResident(String name) {
        authorization = tokens.resident(
                jdbc.queryForObject("SELECT email FROM residents WHERE id = ?", String.class, residentId(name)));
    }

    @Dado("que entro como o gestor da {string}")
    public void logInAsManager(String residence) {
        assertThat(residence).isEqualTo("Residencial Quinta das Acácias"); // the demonstration manager
        authorization = tokens.manager();
    }

    @Dado("que entro como o franqueado de {string}")
    public void logInAsFranchisee(String city) {
        assertThat(city).isEqualTo("Vale da Ria"); // the demonstration franchisee
        authorization = tokens.franchisee();
    }

    @Dado("que entro como o franqueador")
    public void logInAsFranchisor() {
        authorization = tokens.franchisor();
    }

    @Então("vejo só os hubs da residência {string}")
    public void seesOnlyTheResidenceHubs(String residence) {
        List<String> expected = jdbc.queryForList(
                "SELECT name FROM hubs WHERE subfleet_id = ?", String.class, subfleetId(residence));
        MvcTestResult result = get("/api/v1/hubs");
        assertThat(result).hasStatusOk();
        assertThat(expected).isNotEmpty();
        assertThat(this.<List<String>>read(result, "$[*].name")).containsExactlyInAnyOrderElementsOf(expected);
    }

    @E("posso consultar o histórico de utilizações de {string}")
    public void canReadUses(String resident) {
        assertThat(get("/api/v1/residents/%d/uses".formatted(residentId(resident)))).hasStatusOk();
    }

    @Mas("não posso consultar o histórico de utilizações de {string}")
    public void cannotReadUses(String resident) {
        assertThat(get("/api/v1/residents/%d/uses".formatted(residentId(resident))))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @E("não posso ver as franquias")
    public void cannotListFranchises() {
        assertThat(get("/api/v1/franchises")).hasStatus(HttpStatus.FORBIDDEN);
    }

    @E("posso ver a subfrota {string}")
    public void canReadSubfleet(String name) {
        MvcTestResult result = get("/api/v1/subfleets/%d".formatted(subfleetId(name)));
        assertThat(result).hasStatusOk();
        assertThat(this.<String>read(result, "$.name")).isEqualTo(name);
    }

    @Mas("não posso ver a subfrota {string}")
    public void cannotReadSubfleet(String name) {
        assertThat(get("/api/v1/subfleets/%d".formatted(subfleetId(name)))).hasStatus(HttpStatus.FORBIDDEN);
    }

    @E("não posso levantar trotinetes")
    public void cannotStartUse() {
        long scooter = jdbc.queryForObject("SELECT id FROM scooters WHERE code = 'TR-001'", Long.class);
        String body = "{\"scooterId\": %d, \"durationMinutes\": 30}".formatted(scooter);
        assertThat(send(mvc.post().uri("/api/v1/uses"), body)).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Então("vejo só a franquia {string}")
    public void seesOnlyFranchise(String city) {
        assertThat(franchiseCities()).containsExactly(city);
    }

    @Então("vejo as franquias {string} e {string}")
    public void seesFranchises(String first, String second) {
        assertThat(franchiseCities()).contains(first, second);
    }

    @E("não posso registar franquias")
    public void cannotRegisterFranchise() {
        String body = "{\"city\": \"Cidade BR12\", \"holderEmail\": \"titular@br12.exemplo\"}";
        assertThat(send(mvc.post().uri("/api/v1/franchises"), body)).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Mas("não posso definir a tarifa de {string}")
    public void cannotDefineTariff(String city) {
        long franchise = jdbc.queryForObject("SELECT id FROM franchises WHERE city = ?", Long.class, city);
        String body = "{\"ratePerMinuteCents\": 9, \"finePerLateMinuteCents\": 99}";
        assertThat(send(mvc.put().uri("/api/v1/franchises/%d/tariff".formatted(franchise)), body))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    private List<String> franchiseCities() {
        MvcTestResult result = get("/api/v1/franchises");
        assertThat(result).hasStatusOk();
        return read(result, "$[*].city");
    }

    private long residentId(String name) {
        return jdbc.queryForObject("SELECT min(id) FROM residents WHERE name = ?", Long.class, name);
    }

    private long subfleetId(String name) {
        return jdbc.queryForObject("SELECT min(id) FROM subfleets WHERE name = ?", Long.class, name);
    }

    private MvcTestResult get(String uri) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, authorization).exchange();
    }

    private MvcTestResult send(MockMvcTester.MockMvcRequestBuilder request, String body) {
        return request.header(HttpHeaders.AUTHORIZATION, authorization)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    private <T> T read(MvcTestResult result, String path) {
        try {
            return JsonPath.read(result.getResponse().getContentAsString(), path);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
