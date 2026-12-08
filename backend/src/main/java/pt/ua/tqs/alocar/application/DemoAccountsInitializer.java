package pt.ua.tqs.alocar.application;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;

/**
 * BR12: the repository is public, so V13 seeds the demonstration accounts without a password. When
 * alocar.demo.password (env DEMO_PASSWORD) is set, this gives it to them at startup. Demonstration
 * accounts are exactly the six that V13 marks with {@code demo = true} (franchisor, franchisee of Vale
 * da Ria, manager of Quinta das Acácias and the residents tiago.mendes.1, rita.faria.2 and
 * hugo.pires.3@exemplo.pt); no other account ever gets it, whatever its email.
 *
 * <p>It is applied only to demo accounts that have no password and no pending activation link (an
 * invitation in progress decides who sets the password). An account that already has a password keeps
 * it, so changing DEMO_PASSWORD later has no effect on it.
 */
@Component
public class DemoAccountsInitializer implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(DemoAccountsInitializer.class);

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final String demoPassword;

    public DemoAccountsInitializer(
            AccountRepository accounts,
            PasswordEncoder passwordEncoder,
            PasswordPolicy passwordPolicy,
            @Value("${alocar.demo.password:}") String demoPassword) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.demoPassword = demoPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (demoPassword == null || demoPassword.isEmpty()) {
            return;
        }
        passwordPolicy.check(demoPassword);
        List<Account> demoAccounts = accounts.findByDemoTrueAndPasswordHashIsNull().stream()
                .filter(Account::isDemo)
                .filter(account -> !account.isActive())
                .filter(account -> account.getActivationTokenHash() == null)
                .toList();
        demoAccounts.forEach(account -> account.applyDemoPassword(passwordEncoder.encode(demoPassword)));
        accounts.saveAll(demoAccounts);
        LOG.info("Demo password applied to {} demonstration account(s)", demoAccounts.size());
    }
}
