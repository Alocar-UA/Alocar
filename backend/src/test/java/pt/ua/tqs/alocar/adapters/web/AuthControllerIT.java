package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.TestTokens;
import pt.ua.tqs.alocar.TestcontainersConfiguration;

/** BR12: login with the demonstration accounts and GET /me, through the real security filter chain. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestTokens.class})
class AuthControllerIT {

    /** Set by src/test/resources/config/application.properties (alocar.demo.password). */
    private static final String DEMO_PASSWORD = "demo-password-for-tests-only";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestTokens tokens;

    private MvcTestResult login(String email, String password) {
        return mvc.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password))
                .exchange();
    }

    private MvcTestResult me(String authorization) {
        return mvc.get().uri("/api/v1/me").header(HttpHeaders.AUTHORIZATION, authorization).exchange();
    }

    @Test
    @Requirement("SCRUM-361")
    void franchiseeLogsInWithTheDemoPasswordAndGetsTheirFranchise() throws Exception {
        long valeDaRia = jdbc.queryForObject("SELECT id FROM franchises WHERE city = 'Vale da Ria'", Long.class);

        MvcTestResult result = login("franqueado.valedaria@alocar.demo", DEMO_PASSWORD);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("FRANCHISEE");
        assertThat(result).bodyJson().extractingPath("$.franchiseId").asNumber().isEqualTo((int) valeDaRia);
        assertThat(result).bodyJson().extractingPath("$.residentId").isNull();
        assertThat(result).bodyJson().extractingPath("$.subfleetId").isNull();
        assertThat(result).bodyJson().extractingPath("$.expiresAt").isNotNull();
        String token = JsonPath.read(result.getResponse().getContentAsString(), "$.token");

        MvcTestResult me = me("Bearer " + token);

        assertThat(me).hasStatusOk();
        assertThat(me).bodyJson().extractingPath("$.email").isEqualTo("franqueado.valedaria@alocar.demo");
        assertThat(me).bodyJson().extractingPath("$.scopeName").isEqualTo("Vale da Ria");
    }

    @Test
    @Requirement("SCRUM-361")
    void residentLogsInWithTheEmailInAnyCase() {
        MvcTestResult result = login(" Tiago.Mendes.1@Exemplo.PT ", DEMO_PASSWORD);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("RESIDENT");
        assertThat(result).bodyJson().extractingPath("$.residentId").asNumber().isEqualTo(1);
    }

    @Test
    @Requirement("SCRUM-361")
    void wrongPasswordIsUnauthorizedWithTheGenericMessage() {
        MvcTestResult result = login("franqueado.valedaria@alocar.demo", "uma password longa mas errada");

        assertThat(result).hasStatus(401);
        assertThat(result).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Email ou password inválidos");
    }

    @Test
    @Requirement("SCRUM-361")
    void unknownEmailGetsExactlyTheSameAnswerAsAWrongPassword() throws Exception {
        MvcTestResult wrongPassword = login("franqueado.valedaria@alocar.demo", "uma password longa mas errada");
        MvcTestResult unknownEmail = login("ninguem@alocar.demo", DEMO_PASSWORD);

        assertThat(unknownEmail).hasStatus(401);
        assertThat(unknownEmail.getResponse().getContentAsString())
                .isEqualTo(wrongPassword.getResponse().getContentAsString());
    }

    @Test
    @Requirement("SCRUM-361")
    void meWithoutTokenIsUnauthorized() {
        MvcTestResult result = mvc.get().uri("/api/v1/me").exchange();

        assertThat(result).hasStatus(401);
        assertThat(result).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Autenticação necessária");
    }

    @Test
    @Requirement("SCRUM-361")
    void meWithATamperedTokenIsUnauthorized() {
        String token = tokens.manager();
        String tampered = token.substring(0, token.length() - 4)
                + (token.endsWith("AAAA") ? "BBBB" : "AAAA");

        MvcTestResult result = me(tampered);

        assertThat(result).hasStatus(401);
        assertThat(result).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Autenticação necessária");
    }

    @Test
    @Requirement("SCRUM-361")
    void meNamesTheScopeOfEachRole() {
        long acacias = jdbc.queryForObject(
                "SELECT id FROM subfleets WHERE name = 'Residencial Quinta das Acácias'", Long.class);

        MvcTestResult manager = me(tokens.manager());
        assertThat(manager).hasStatusOk();
        assertThat(manager).bodyJson().extractingPath("$.role").isEqualTo("MANAGER");
        assertThat(manager).bodyJson().extractingPath("$.subfleetId").asNumber().isEqualTo((int) acacias);
        assertThat(manager).bodyJson().extractingPath("$.scopeName").isEqualTo("Residencial Quinta das Acácias");

        MvcTestResult franchisor = me(tokens.franchisor());
        assertThat(franchisor).hasStatusOk();
        assertThat(franchisor).bodyJson().extractingPath("$.role").isEqualTo("FRANCHISOR");
        assertThat(franchisor).bodyJson().extractingPath("$.scopeName").isEqualTo("Rede Alocar");

        MvcTestResult resident = me(tokens.resident("tiago.mendes.1@exemplo.pt"));
        assertThat(resident).hasStatusOk();
        assertThat(resident).bodyJson().extractingPath("$.email").isEqualTo("tiago.mendes.1@exemplo.pt");
        assertThat(resident).bodyJson().extractingPath("$.scopeName").isEqualTo("Tiago Mendes");
    }

    /** A stale token left in the client must not stop the public endpoints from answering. */
    @Test
    @Requirement("SCRUM-361")
    void loginWithAStaleBearerTokenStillLogsIn() {
        MvcTestResult result = mvc.post()
                .uri("/api/v1/auth/login")
                .header(HttpHeaders.AUTHORIZATION, "Bearer garbage")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"franqueado.valedaria@alocar.demo\", \"password\": \"%s\"}"
                        .formatted(DEMO_PASSWORD))
                .exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("FRANCHISEE");
    }

    @Test
    @Requirement("SCRUM-361")
    void otherPublicEndpointsWithAStaleBearerTokenReachTheirController() {
        MvcTestResult activation = mvc.post()
                .uri("/api/v1/activations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer garbage")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\": \"link-que-nao-existe\", \"password\": \"uma frase longa e secreta\"}")
                .exchange();
        MvcTestResult signUp = mvc.post()
                .uri("/api/v1/residents")
                .header(HttpHeaders.AUTHORIZATION, "Bearer garbage")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"joinToken\": \"link-que-nao-existe\", \"name\": \"Marta Lopes\","
                        + " \"email\": \"marta@exemplo.pt\", \"password\": \"uma frase longa e secreta\"}")
                .exchange();
        MvcTestResult health = mvc.get()
                .uri("/actuator/health")
                .header(HttpHeaders.AUTHORIZATION, "Bearer garbage")
                .exchange();

        assertThat(activation).hasStatus(410);
        assertThat(signUp).hasStatus(404);
        assertThat(health).hasStatusOk();
    }

    @Test
    @Requirement("SCRUM-361")
    void aStaleBearerTokenOnAProtectedEndpointIsStillUnauthorized() {
        assertThat(me("Bearer garbage")).hasStatus(401);
    }
}
