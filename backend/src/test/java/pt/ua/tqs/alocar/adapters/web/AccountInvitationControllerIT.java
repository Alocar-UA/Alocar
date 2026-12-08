package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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

/**
 * BR12 / US16: registering franchises, inviting holders and managers, and activating the account
 * with the link, through the real security filter chain. Cities, subfleets and emails carry a
 * unique suffix and are removed after each test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestTokens.class})
class AccountInvitationControllerIT {

    private static final String EMAIL_DOMAIN = "@it-convites.exemplo";
    private static final String PREFIX = "IT Convites ";
    private static final String PASSWORD = "uma frase longa e secreta para o teste";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestTokens tokens;

    private final String suffix = UUID.randomUUID().toString().substring(0, 8);
    private long ownSubfleet;

    @BeforeEach
    void createSubfleetOfValeDaRia() {
        long valeDaRia = jdbc.queryForObject("SELECT id FROM franchises WHERE city = 'Vale da Ria'", Long.class);
        ownSubfleet = jdbc.queryForObject(
                "INSERT INTO subfleets (franchise_id, name, join_token, join_link_active)"
                        + " VALUES (?, ?, ?, true) RETURNING id",
                Long.class,
                valeDaRia,
                PREFIX + suffix,
                UUID.randomUUID().toString());
    }

    @AfterEach
    void removeWhatTheTestCreated() {
        jdbc.update("DELETE FROM accounts WHERE email LIKE ?", "%" + EMAIL_DOMAIN);
        jdbc.update("DELETE FROM subfleets WHERE name LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM franchises WHERE city LIKE ?", PREFIX + "%");
    }

    private String email(String user) {
        return user + "." + suffix + EMAIL_DOMAIN;
    }

    private MvcTestResult post(String uri, String authorization, String body) {
        var request = mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(body);
        if (authorization != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        return request.exchange();
    }

    private MvcTestResult registerFranchise(String authorization, String city, String holderEmail) {
        return post(
                "/api/v1/franchises",
                authorization,
                "{\"city\": \"%s\", \"holderEmail\": \"%s\"}".formatted(city, holderEmail));
    }

    private MvcTestResult inviteManager(String authorization, long subfleetId, String email) {
        return post(
                "/api/v1/subfleets/" + subfleetId + "/manager",
                authorization,
                "{\"email\": \"%s\"}".formatted(email));
    }

    private MvcTestResult activate(String token, String password) {
        return post(
                "/api/v1/activations", null, "{\"token\": \"%s\", \"password\": \"%s\"}".formatted(token, password));
    }

    private MvcTestResult login(String email, String password) {
        return post(
                "/api/v1/auth/login", null, "{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password));
    }

    private static String read(MvcTestResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    @Test
    @Requirement("SCRUM-361")
    void franchisorRegistersAFranchiseAndGetsTheHolderActivationLink() {
        String city = PREFIX + "Cidade Teste " + suffix;

        MvcTestResult result = registerFranchise(tokens.franchisor(), city, email("titular"));

        assertThat(result).hasStatus(201);
        assertThat(result).headers().containsHeader("Location");
        assertThat(result).bodyJson().extractingPath("$.franchiseId").isNotNull();
        assertThat(result).bodyJson().extractingPath("$.city").isEqualTo(city);
        assertThat(result).bodyJson().extractingPath("$.holderEmail").isEqualTo(email("titular"));
        assertThat(result).bodyJson().extractingPath("$.activationToken").asString().hasSize(43);
        assertThat(result).bodyJson().extractingPath("$.activationExpiresAt").isNotNull();
    }

    @Test
    @Requirement("SCRUM-361")
    void registeringAnExistingCityIsAConflict() {
        MvcTestResult result = registerFranchise(tokens.franchisor(), "Vale da Ria", email("titular"));

        assertThat(result).hasStatus(409);
        assertThat(result).bodyJson().extractingPath("$.rule").isEqualTo("CITY_TAKEN");
    }

    @Test
    @Requirement("SCRUM-361")
    void registeringAnExistingCityInAnotherCaseIsAConflict() {
        MvcTestResult result = registerFranchise(tokens.franchisor(), "vale da ria", email("titular"));

        assertThat(result).hasStatus(409);
        assertThat(result).bodyJson().extractingPath("$.rule").isEqualTo("CITY_TAKEN");
    }

    /** A demo account re-invited to a real email is no longer a demo account (no demo password). */
    @Test
    @Requirement("SCRUM-361")
    void reInvitingTheDemoManagerWithARealEmailMakesItAnOrdinaryAccount() {
        long acacias = jdbc.queryForObject(
                "SELECT id FROM subfleets WHERE name = 'Residencial Quinta das Acácias'", Long.class);
        String franchisee = tokens.franchisee();
        String savedHash = jdbc.queryForObject(
                "SELECT password_hash FROM accounts WHERE email = 'gestor.acacias@alocar.demo'", String.class);
        jdbc.update("UPDATE accounts SET password_hash = NULL WHERE email = 'gestor.acacias@alocar.demo'");
        try {
            assertThat(inviteManager(franchisee, acacias, email("gestora"))).hasStatus(201);

            assertThat(jdbc.queryForObject(
                            "SELECT demo FROM accounts WHERE subfleet_id = ? AND role = 'MANAGER'",
                            Boolean.class,
                            acacias))
                    .isFalse();
        } finally {
            jdbc.update(
                    "UPDATE accounts SET email = 'gestor.acacias@alocar.demo', password_hash = ?, demo = true,"
                            + " activation_token_hash = NULL, activation_expires_at = NULL"
                            + " WHERE subfleet_id = ? AND role = 'MANAGER'",
                    savedHash,
                    acacias);
        }
    }

    @Test
    @Requirement("SCRUM-361")
    void franchiseeCannotRegisterFranchises() {
        MvcTestResult result = registerFranchise(tokens.franchisee(), PREFIX + "Proibida " + suffix, email("t"));

        assertThat(result).hasStatus(403);
        assertThat(result).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    @Requirement("SCRUM-361")
    void registeringWithoutTokenIsUnauthorized() {
        MvcTestResult result = registerFranchise(null, PREFIX + "Sem Token " + suffix, email("t"));

        assertThat(result).hasStatus(401);
    }

    @Test
    @Requirement("SCRUM-361")
    void franchiseeCannotInviteAManagerInAnotherFranchise() {
        long farolAzul = jdbc.queryForObject("SELECT id FROM subfleets WHERE name = 'Residência Farol Azul'", Long.class);

        MvcTestResult result = inviteManager(tokens.franchisee(), farolAzul, email("gestor"));

        assertThat(result).hasStatus(403);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM accounts WHERE subfleet_id = ?", Integer.class, farolAzul))
                .isZero();
    }

    @Test
    @Requirement("SCRUM-361")
    void franchiseeInvitesTheManagerOfTheirSubfleet() {
        MvcTestResult result = inviteManager(tokens.franchisee(), ownSubfleet, email("gestor"));

        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.accountId").isNotNull();
        assertThat(result).bodyJson().extractingPath("$.email").isEqualTo(email("gestor"));
        assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("MANAGER");
        assertThat(result).bodyJson().extractingPath("$.activationToken").asString().hasSize(43);
        assertThat(result).bodyJson().extractingPath("$.activationExpiresAt").isNotNull();
    }

    @Test
    @Requirement("SCRUM-361")
    void managerCannotInviteAManager() {
        assertThat(inviteManager(tokens.manager(), ownSubfleet, email("gestor"))).hasStatus(403);
    }

    @Test
    @Requirement("SCRUM-361")
    void franchisorInvitesTheHolderOfAFranchise() {
        MvcTestResult registered = registerFranchise(tokens.franchisor(), PREFIX + "Titular " + suffix, email("t1"));
        Number franchiseId = JsonPath.read(contentOf(registered), "$.franchiseId");

        MvcTestResult result = post(
                "/api/v1/franchises/" + franchiseId + "/holder",
                tokens.franchisor(),
                "{\"email\": \"%s\"}".formatted(email("t2")));

        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.email").isEqualTo(email("t2"));
        assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("FRANCHISEE");
        assertThat(post(
                        "/api/v1/franchises/" + franchiseId + "/holder",
                        tokens.franchisee(),
                        "{\"email\": \"%s\"}".formatted(email("t3"))))
                .hasStatus(403);
    }

    @Test
    @Requirement("SCRUM-361")
    void activationFollowedByLoginSucceeds() throws Exception {
        String token = read(inviteManager(tokens.franchisee(), ownSubfleet, email("gestor")), "$.activationToken");

        assertThat(activate(token, PASSWORD)).hasStatus(204);

        MvcTestResult login = login(email("gestor"), PASSWORD);
        assertThat(login).hasStatusOk();
        assertThat(login).bodyJson().extractingPath("$.role").isEqualTo("MANAGER");
        assertThat(login).bodyJson().extractingPath("$.subfleetId").asNumber().isEqualTo((int) ownSubfleet);
    }

    @Test
    @Requirement("SCRUM-361")
    void usedOrUnknownLinkIsGoneWithTheSameAnswer() throws Exception {
        String token = read(inviteManager(tokens.franchisee(), ownSubfleet, email("gestor")), "$.activationToken");
        assertThat(activate(token, PASSWORD)).hasStatus(204);

        MvcTestResult used = activate(token, PASSWORD);
        MvcTestResult unknown = activate("link-que-nao-existe", PASSWORD);

        assertThat(used).hasStatus(410);
        assertThat(used).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(used).bodyJson().extractingPath("$.detail").isEqualTo("O link de ativação é inválido ou expirou");
        assertThat(contentOf(unknown)).isEqualTo(contentOf(used));
    }

    @Test
    @Requirement("SCRUM-361")
    void weakPasswordIsABadRequestAndTheLinkStillWorks() throws Exception {
        String token = read(inviteManager(tokens.franchisee(), ownSubfleet, email("gestor")), "$.activationToken");

        assertThat(activate(token, "curta")).hasStatus(400);
        assertThat(activate(token, PASSWORD)).hasStatus(204);
    }

    private static String contentOf(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
