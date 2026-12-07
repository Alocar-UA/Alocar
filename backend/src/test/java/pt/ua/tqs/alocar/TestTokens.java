package pt.ua.tqs.alocar;

import org.springframework.boot.test.context.TestComponent;
import pt.ua.tqs.alocar.adapters.security.TokenIssuer;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;

/**
 * BR12: Authorization header values for the integration tests, issued by the real {@link TokenIssuer}
 * for the demonstration accounts seeded by V13 (or any saved account). Import it in the IT.
 */
@TestComponent
public class TestTokens {

    private final AccountRepository accounts;
    private final TokenIssuer tokenIssuer;

    public TestTokens(AccountRepository accounts, TokenIssuer tokenIssuer) {
        this.accounts = accounts;
        this.tokenIssuer = tokenIssuer;
    }

    public String resident(String email) {
        return forEmail(email);
    }

    public String manager() {
        return forEmail("gestor.acacias@alocar.demo");
    }

    public String franchisee() {
        return forEmail("franqueado.valedaria@alocar.demo");
    }

    public String franchisor() {
        return forEmail("franqueador@alocar.demo");
    }

    public String forAccount(Account account) {
        return "Bearer " + tokenIssuer.issue(account).token();
    }

    private String forEmail(String email) {
        return forAccount(accounts.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("No account with email " + email)));
    }
}
