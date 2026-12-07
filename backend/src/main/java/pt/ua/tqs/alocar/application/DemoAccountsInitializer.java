package pt.ua.tqs.alocar.application;

import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;
import pt.ua.tqs.alocar.domain.Role;

/**
 * BR12: the repository is public, so V13 seeds the demonstration accounts without a password. When
 * alocar.demo.password (env DEMO_PASSWORD) is set, this gives it to them at startup. Demonstration
 * accounts are those still without a password whose email is in the demo domain, plus the residents
 * seeded by V13 (residents who sign up always have one). Invited managers and franchisees outside the
 * demo domain never get it.
 */
@Component
public class DemoAccountsInitializer implements ApplicationRunner {

    static final String DEMO_DOMAIN = "@alocar.demo";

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
        List<Account> demoAccounts = accounts.findByPasswordHashIsNull().stream()
                .filter(account -> !account.isActive())
                .filter(DemoAccountsInitializer::isDemoAccount)
                .toList();
        demoAccounts.forEach(account -> account.applyDemoPassword(passwordEncoder.encode(demoPassword)));
        accounts.saveAll(demoAccounts);
        LOG.info("Demo password applied to {} demonstration account(s)", demoAccounts.size());
    }

    private static boolean isDemoAccount(Account account) {
        return account.getEmail().toLowerCase(Locale.ROOT).endsWith(DEMO_DOMAIN) || account.getRole() == Role.RESIDENT;
    }
}
