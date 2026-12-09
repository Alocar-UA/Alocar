package pt.ua.tqs.alocar.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import java.io.UnsupportedEncodingException;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.TestTokens;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;

/**
 * Steps for US08 (the manager of a residence gets its join link to share it with the residents).
 * Franchises, subfleets and their join links come from {@link SubfleetSteps} (same scenario); the
 * manager reads their residence through the REST API with their own token (BR12).
 */
public class JoinLinkSteps {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private TestTokens tokens;

    @Autowired
    private MutableClock clock;

    @Autowired
    private SubfleetSteps subfleets;

    private final Map<String, Account> managerBySubfleet = new HashMap<>();
    private MvcTestResult lastResult;
    private String sharedToken;
    private String previouslySharedToken;

    @E("a {string} tem um gestor")
    public void subfleetHasManager(String subfleet) {
        Long subfleetId = subfleets.subfleetIdOf(subfleet);
        // Inviting the manager is SCRUM-361; the account is saved directly, as SubfleetSteps does for franchisees.
        String email = "gestor.us08-" + subfleetId + "@exemplo.pt";
        managerBySubfleet.put(subfleet, accounts.save(Account.invitedManager(subfleetId, email, clock.instant())));
    }

    @Quando("o gestor da {string} abre a sua residência")
    public void managerOpensTheirResidence(String subfleet) {
        managerReads(subfleet, subfleet);
    }

    @Dado("que o gestor da {string} partilhou o link de adesão")
    public void managerSharedTheLink(String subfleet) {
        managerOpensTheirResidence(subfleet);
        seesJoinLink(subfleet);
        previouslySharedToken = sharedToken;
    }

    @Quando("o gestor da {string} tenta ver a {string}")
    public void managerReads(String managerSubfleet, String subfleet) {
        lastResult = mvc.get()
                .uri("/api/v1/subfleets/{subfleetId}", subfleets.subfleetIdOf(subfleet))
                .header(HttpHeaders.AUTHORIZATION, tokens.forAccount(managerBySubfleet.get(managerSubfleet)))
                .exchange();
    }

    @Então("vê o link de adesão da {string} para partilhar")
    public void seesJoinLink(String subfleet) {
        assertThat(lastResult).hasStatusOk();
        Map<String, Object> residence = json("$");
        assertThat(residence).containsEntry("name", subfleet).containsEntry("joinLinkActive", true);
        sharedToken = (String) residence.get("joinToken");
        assertThat(sharedToken).isNotBlank().isEqualTo(subfleets.joinTokenOf(subfleet));
    }

    @Então("vê que o link de adesão está desativado e não tem link para partilhar")
    public void seesDisabledLink() {
        assertThat(lastResult).hasStatusOk();
        Map<String, Object> residence = json("$");
        assertThat(residence).containsEntry("joinLinkActive", false);
        assertThat(residence.get("joinToken")).isNull();
    }

    @E("{string} cria conta com o link que o gestor partilhou e fica na {string}")
    public void signsUpWithSharedLink(String name, String subfleet) {
        MvcTestResult result = signUp(name, sharedToken);
        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.subfleetName").isEqualTo(subfleet);
    }

    @E("o link que o gestor partilhou antes deixa de servir para criar conta")
    public void previouslySharedLinkNoLongerWorks() {
        assertThat(previouslySharedToken).isNotEqualTo(sharedToken);
        assertThat(signUp("Rui Costa", previouslySharedToken)).hasStatus(404);
    }

    @Então("o acesso é recusado e não vê o link da {string}")
    public void accessRefused(String subfleet) throws UnsupportedEncodingException {
        assertThat(lastResult).hasStatus(403);
        assertThat(lastResult.getResponse().getContentAsString()).doesNotContain(subfleets.joinTokenOf(subfleet));
    }

    private MvcTestResult signUp(String name, String joinToken) {
        String email = name.toLowerCase().replace(' ', '.') + "+us08-" + subfleets.subfleetIdOf("Residência Ria Nova")
                + "@exemplo.pt";
        return mvc.post()
                .uri("/api/v1/residents")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"joinToken\": \"%s\", \"name\": \"%s\", \"email\": \"%s\", \"password\": \"%s\"}"
                        .formatted(joinToken, name, email, AccountSteps.PASSWORD))
                .exchange();
    }

    private <T> T json(String path) {
        try {
            return JsonPath.read(lastResult.getResponse().getContentAsString(), path);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
