package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.TestcontainersConfiguration;

/** US01 through HTTP, service, JPA and Flyway on a real PostgreSQL, using the seeded residence. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ResidentControllerIT {

    private static final String PASSWORD = "uma frase longa e secreta para o teste";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private long acacias;
    private String acaciasJoinToken;

    @BeforeEach
    void setUp() {
        acacias = jdbc.queryForObject(
                "SELECT id FROM subfleets WHERE name = 'Residencial Quinta das Acácias'", Long.class);
        acaciasJoinToken = jdbc.queryForObject("SELECT join_token FROM subfleets WHERE id = ?", String.class, acacias);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM accounts WHERE email LIKE '%@teste.exemplo.pt'");
        jdbc.update("DELETE FROM residents WHERE email LIKE '%@teste.exemplo.pt'");
        jdbc.update("UPDATE subfleets SET join_link_active = TRUE");
    }

    @Test
    @Requirement("SCRUM-89")
    void signUpThroughTheJoinLinkCreatesTheResidentInItsSubfleet() {
        MvcTestResult result = signUp(acaciasJoinToken, "Marta Lopes", "Marta@Teste.Exemplo.PT");

        assertThat(result).hasStatus(201);
        assertThat(result).headers().hasValue("Location", "/api/v1/residents/" + residentId("marta@teste.exemplo.pt"));
        assertThat(result).bodyJson().extractingPath("$.subfleetId").asNumber().isEqualTo((int) acacias);
        assertThat(result).bodyJson().extractingPath("$.subfleetName").isEqualTo("Residencial Quinta das Acácias");
        assertThat(result).bodyJson().extractingPath("$.email").isEqualTo("marta@teste.exemplo.pt");
    }

    @Test
    @Requirement("SCRUM-89")
    void unknownJoinLinkIsNotFound() {
        assertThat(signUp("link-que-nao-existe", "Marta Lopes", "marta@teste.exemplo.pt")).hasStatus(404);
    }

    @Test
    @Requirement("SCRUM-89")
    void disabledJoinLinkIsGone() {
        jdbc.update("UPDATE subfleets SET join_link_active = FALSE WHERE id = ?", acacias);

        assertThat(signUp(acaciasJoinToken, "Marta Lopes", "marta@teste.exemplo.pt")).hasStatus(410);
    }

    @Test
    @Requirement("SCRUM-89")
    void br2SecondAccountWithTheSameEmailIsRefused() {
        assertThat(signUp(acaciasJoinToken, "Marta Lopes", "marta@teste.exemplo.pt")).hasStatus(201);

        MvcTestResult result = signUp(acaciasJoinToken, "Marta Lopes", "MARTA@teste.exemplo.pt");

        assertThat(result).hasStatus(409);
        assertThat(result).bodyJson().extractingPath("$.rule").isEqualTo("BR2");
    }

    /** The name and email are trimmed before validation, as the resident stores them. */
    @Test
    @Requirement("SCRUM-89")
    void surroundingSpacesInNameAndEmailAreIgnored() {
        MvcTestResult result = signUp(acaciasJoinToken, "  Marta Lopes ", " Marta@teste.exemplo.pt ");

        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("Marta Lopes");
        assertThat(result).bodyJson().extractingPath("$.email").isEqualTo("marta@teste.exemplo.pt");
    }

    @Test
    @Requirement("SCRUM-89")
    void invalidEmailOrMissingNameIsABadRequest() {
        assertThat(signUp(acaciasJoinToken, "Marta Lopes", "nao-e-um-email")).hasStatus(400);
        assertThat(signUp(acaciasJoinToken, " ", "marta@teste.exemplo.pt")).hasStatus(400);
    }

    /** BR12: the resident chooses the password at sign-up; it logs in with it afterwards. */
    @Test
    @Requirement({"SCRUM-89", "SCRUM-361"})
    void residentWhoSignsUpLogsInWithTheirPassword() {
        assertThat(signUp(acaciasJoinToken, "Marta Lopes", "Marta@teste.exemplo.pt")).hasStatus(201);

        MvcTestResult login = mvc.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"marta@teste.exemplo.pt\", \"password\": \"%s\"}".formatted(PASSWORD))
                .exchange();

        assertThat(login).hasStatus(200);
        assertThat(login).bodyJson().extractingPath("$.role").isEqualTo("RESIDENT");
        assertThat(login).bodyJson().extractingPath("$.residentId").asNumber()
                .isEqualTo((int) residentId("marta@teste.exemplo.pt"));
    }

    @Test
    @Requirement({"SCRUM-89", "SCRUM-361"})
    void signUpWithoutPasswordIsABadRequest() {
        MvcTestResult result = mvc.post()
                .uri("/api/v1/residents")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"joinToken\": \"%s\", \"name\": \"Marta Lopes\", \"email\": \"marta@teste.exemplo.pt\"}"
                        .formatted(acaciasJoinToken))
                .exchange();

        assertThat(result).hasStatus(400);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM residents WHERE email = 'marta@teste.exemplo.pt'", Integer.class))
                .isZero();
    }

    /** BR12: 14 characters is one short of the minimum; the policy says why. */
    @Test
    @Requirement({"SCRUM-89", "SCRUM-361"})
    void passwordShorterThanThePolicyIsABadRequestWithItsMessage() {
        MvcTestResult result = signUp(acaciasJoinToken, "Marta Lopes", "marta@teste.exemplo.pt", "catorze-letras");

        assertThat(result).hasStatus(400);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .isEqualTo("A password tem de ter pelo menos 15 caracteres");
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM residents WHERE email = 'marta@teste.exemplo.pt'", Integer.class))
                .isZero();
    }

    /** BR12: an email already used by another account (here the demo manager) is refused. */
    @Test
    @Requirement({"SCRUM-89", "SCRUM-361"})
    void emailOfAnotherAccountIsTaken() {
        MvcTestResult result = signUp(acaciasJoinToken, "Marta Lopes", "gestor.acacias@alocar.demo");

        assertThat(result).hasStatus(409);
        assertThat(result).bodyJson().extractingPath("$.rule").isEqualTo("EMAIL_TAKEN");
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM residents WHERE email = 'gestor.acacias@alocar.demo'", Integer.class))
                .isZero();
    }

    /** BR12: demo accounts are the seeded emails, not names; a namesake who signs up is not one. */
    @Test
    @Requirement({"SCRUM-89", "SCRUM-361"})
    void aNamesakeOfADemoResidentWhoSignsUpIsNotADemoAccount() {
        assertThat(signUp(acaciasJoinToken, "Tiago Mendes", "tiago.mendes@teste.exemplo.pt")).hasStatus(201);

        assertThat(jdbc.queryForObject(
                        "SELECT demo FROM accounts WHERE email = 'tiago.mendes@teste.exemplo.pt'", Boolean.class))
                .isFalse();
        MvcTestResult demoLogin = mvc.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"tiago.mendes@teste.exemplo.pt\","
                        + " \"password\": \"demo-password-for-tests-only\"}")
                .exchange();
        assertThat(demoLogin).hasStatus(401);
    }

    private MvcTestResult signUp(String joinToken, String name, String email) {
        return signUp(joinToken, name, email, PASSWORD);
    }

    private MvcTestResult signUp(String joinToken, String name, String email, String password) {
        return mvc.post()
                .uri("/api/v1/residents")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"joinToken\": \"%s\", \"name\": \"%s\", \"email\": \"%s\", \"password\": \"%s\"}"
                        .formatted(joinToken, name, email, password))
                .exchange();
    }

    private long residentId(String email) {
        return jdbc.queryForObject("SELECT id FROM residents WHERE email = ?", Long.class, email);
    }
}
