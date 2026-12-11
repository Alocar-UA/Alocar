package pt.ua.tqs.alocar.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.After;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.TestTokens;

/**
 * Steps for US16 (register a franchise and invite its holder) and the invitation of managers, with
 * activation links (BR12). Cities and emails get a unique suffix per scenario; requests go through
 * the REST API with real tokens.
 */
public class InvitationSteps {

    private static final AtomicInteger SCENARIO = new AtomicInteger();

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TestTokens tokens;

    private final int scenario = SCENARIO.incrementAndGet();
    private long movedMinutes;
    private MvcTestResult lastResult;
    private Number franchiseId;
    private String registeredCity;
    private String holderEmail;
    private String holderToken;
    private String holderPassword;
    private String franchiseeAuthorization;
    private Number subfleetId;
    private String managerEmail;
    private String managerToken;
    private String managerPassword;

    @After
    public void restoreClock() {
        clock.advanceMinutes(-movedMinutes);
    }

    @Quando("o franqueador regista a franquia {string} com o titular {string}")
    public void franchisorRegistersFranchise(String city, String email) {
        holderEmail = unique(email);
        lastResult = registerFranchise(tokens.franchisor(), city, holderEmail);
        assertThat(lastResult).hasStatus(201);
        registeredCity = city(city);
        franchiseId = json("$.franchiseId");
        holderToken = json("$.activationToken");
    }

    @Então("a franquia {string} é criada com uma frota vazia")
    public void franchiseCreatedWithAnEmptyFleet(String city) {
        assertThat(this.<String>json("$.city")).isEqualTo(city(city));
        MvcTestResult franchises = asFranchisor("/api/v1/franchises");
        assertThat(this.<List<String>>read(franchises, "$[?(@.id == %d)].city".formatted(franchiseId.longValue())))
                .containsExactly(city(city));
        assertThat(this.<List<?>>read(asFranchisor("/api/v1/franchises/" + franchiseId + "/subfleets"), "$"))
                .isEmpty();
        assertThat(this.<List<?>>read(asFranchisor("/api/v1/franchises/" + franchiseId + "/hubs"), "$"))
                .isEmpty();
    }

    @Então("o titular é convidado a configurá-la com um link de ativação válido por {int} horas")
    public void holderInvitedWithAnActivationLink(int hours) {
        assertThat(this.<String>json("$.holderEmail")).isEqualTo(holderEmail);
        assertThat(holderToken).isNotBlank();
        assertThat(Instant.parse(json("$.activationExpiresAt")))
                .isEqualTo(clock.instant().plus(Duration.ofHours(hours)));
        // Invited, not active yet: no password works until the link is used.
        assertThat(login(holderEmail, "uma frase longa e secreta do titular")).hasStatus(401);
    }

    @Quando("o franqueador tenta registar outra franquia em {string} com o titular {string}")
    public void franchisorTriesToRegisterAnotherFranchise(String city, String email) {
        lastResult = registerFranchise(tokens.franchisor(), city, unique(email));
    }

    @Então("a franquia não é registada porque já existe uma franquia nesta cidade")
    public void franchiseRefusedBecauseTheCityIsTaken() {
        assertThat(lastResult).hasStatus(409);
        assertThat(this.<String>json("$.rule")).isEqualTo("CITY_TAKEN");
        assertThat(this.<String>json("$.detail")).isEqualTo("Já existe uma franquia nesta cidade");
        List<String> cities = read(asFranchisor("/api/v1/franchises"), "$[*].city");
        assertThat(cities).filteredOn(c -> c.equalsIgnoreCase(registeredCity)).containsExactly(registeredCity);
    }

    @Então("o email {string} fica livre para ser titular de outra franquia")
    public void emailStaysFree(String email) {
        assertThat(registerFranchise(tokens.franchisor(), "Lagoa Serena Norte", unique(email))).hasStatus(201);
    }

    @Dado("que o franqueador registou a franquia {string} com o titular {string}")
    public void franchisorRegisteredFranchise(String city, String email) {
        franchisorRegistersFranchise(city, email);
    }

    @Dado("que passaram {int} horas")
    public void hoursPassed(int hours) {
        clock.advanceMinutes(hours * 60L);
        movedMinutes += hours * 60L;
    }

    @Quando("o titular ativa a conta com a password {string}")
    public void holderActivates(String password) {
        holderPassword = password;
        lastResult = activate(holderToken, password);
    }

    @Então("o titular entra como franqueado de {string}")
    public void holderLogsInAsFranchisee(String city) {
        assertThat(lastResult).hasStatus(204);
        MvcTestResult login = login(holderEmail, holderPassword);
        assertThat(login).hasStatusOk();
        assertThat(login).bodyJson().extractingPath("$.role").isEqualTo("FRANCHISEE");
        franchiseeAuthorization = "Bearer " + read(login, "$.token");
        MvcTestResult me = me(franchiseeAuthorization);
        assertThat(me).hasStatusOk();
        assertThat(this.<Number>read(me, "$.franchiseId").longValue()).isEqualTo(franchiseId.longValue());
        assertThat(this.<String>read(me, "$.scopeName")).isEqualTo(city(city));
    }

    @Quando("o franqueado cria a subfrota {string} e convida o gestor {string}")
    public void franchiseeCreatesSubfleetAndInvitesManager(String name, String email) {
        MvcTestResult subfleet = mvc.post()
                .uri("/api/v1/franchises/{id}/subfleets", franchiseId)
                .header(HttpHeaders.AUTHORIZATION, franchiseeAuthorization)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"%s\"}".formatted(name))
                .exchange();
        assertThat(subfleet).hasStatus(201);
        subfleetId = read(subfleet, "$.id");
        managerEmail = unique(email);
        MvcTestResult invitation = mvc.post()
                .uri("/api/v1/subfleets/{id}/manager", subfleetId)
                .header(HttpHeaders.AUTHORIZATION, franchiseeAuthorization)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\"}".formatted(managerEmail))
                .exchange();
        assertThat(invitation).hasStatus(201);
        assertThat(this.<String>read(invitation, "$.role")).isEqualTo("MANAGER");
        managerToken = read(invitation, "$.activationToken");
    }

    @Quando("o gestor ativa a conta com a password {string}")
    public void managerActivates(String password) {
        managerPassword = password;
        lastResult = activate(managerToken, password);
        assertThat(lastResult).hasStatus(204);
    }

    @Então("o gestor entra e só vê a subfrota {string}")
    public void managerLogsInAndSeesOnlyTheSubfleet(String name) {
        MvcTestResult login = login(managerEmail, managerPassword);
        assertThat(login).hasStatusOk();
        assertThat(login).bodyJson().extractingPath("$.role").isEqualTo("MANAGER");
        MvcTestResult me = me("Bearer " + read(login, "$.token"));
        assertThat(me).hasStatusOk();
        assertThat(this.<Number>read(me, "$.subfleetId").longValue()).isEqualTo(subfleetId.longValue());
        assertThat(this.<String>read(me, "$.scopeName")).isEqualTo(name);
    }

    @Então("a conta não é ativada porque o link é inválido ou expirou")
    public void notActivatedBecauseLinkInvalid() {
        assertThat(lastResult).hasStatus(410);
        assertThat(this.<String>json("$.detail")).isEqualTo("O link de ativação é inválido ou expirou");
    }

    @Então("o titular não consegue entrar com a password {string}")
    public void holderCannotLogIn(String password) {
        assertThat(login(holderEmail, password)).hasStatus(401);
    }

    @Quando("o franqueado de {string} tenta registar a franquia {string} com o titular {string}")
    public void franchiseeTriesToRegisterFranchise(String ownCity, String city, String email) {
        assertThat(ownCity).isEqualTo("Vale da Ria"); // the demonstration franchisee
        lastResult = registerFranchise(tokens.franchisee(), city, unique(email));
    }

    @Então("a franquia não é registada por falta de permissão")
    public void franchiseRefusedForbidden() {
        assertThat(lastResult).hasStatus(403);
    }

    private MvcTestResult registerFranchise(String authorization, String city, String email) {
        return mvc.post()
                .uri("/api/v1/franchises")
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"city\": \"%s\", \"holderEmail\": \"%s\"}".formatted(city(city), email))
                .exchange();
    }

    private MvcTestResult asFranchisor(String uri) {
        MvcTestResult result = mvc.get()
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, tokens.franchisor())
                .exchange();
        assertThat(result).hasStatusOk();
        return result;
    }

    private MvcTestResult activate(String token, String password) {
        return mvc.post()
                .uri("/api/v1/activations")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\": \"%s\", \"password\": \"%s\"}".formatted(token, password))
                .exchange();
    }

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

    /** Lagoa Serena becomes «Lagoa Serena #7» in scenario 7, so the city stays unique. */
    private String city(String city) {
        return city + " #" + scenario;
    }

    /** titular@lagoa.exemplo becomes titular+7@lagoa.exemplo in scenario 7. */
    private String unique(String email) {
        return email.replace("@", "+" + scenario + "@");
    }

    private <T> T json(String path) {
        return read(lastResult, path);
    }

    private <T> T read(MvcTestResult result, String path) {
        try {
            return JsonPath.read(result.getResponse().getContentAsString(), path);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
