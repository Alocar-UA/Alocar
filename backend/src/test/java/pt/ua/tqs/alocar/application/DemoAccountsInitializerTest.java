package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;

/** BR12: the demonstration accounts get alocar.demo.password at startup; no other account does. */
@ExtendWith(MockitoExtension.class)
class DemoAccountsInitializerTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");
    private static final String DEMO_PASSWORD = "demo-password-for-tests-only";

    @Mock
    private AccountRepository accounts;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    /** Only V13 marks demonstration accounts; the application never does. */
    private static Account seededDemo(Account account) {
        ReflectionTestUtils.setField(account, "demo", true);
        return account;
    }

    private DemoAccountsInitializer initializer(String demoPassword) {
        return new DemoAccountsInitializer(accounts, passwordEncoder, new PasswordPolicy(), demoPassword);
    }

    @Test
    void demoAccountsWithoutPasswordGetABcryptHashOfTheDemoPassword() {
        Account manager = seededDemo(Account.invitedManager(5L, "gestor.acacias@alocar.demo", NOW));
        Account franchisee = seededDemo(Account.invitedFranchisee(9L, "franqueado.valedaria@alocar.demo", NOW));
        Account resident = seededDemo(Account.resident(1L, "tiago.mendes.1@exemplo.pt", null, NOW));
        when(accounts.findByDemoTrueAndPasswordHashIsNull()).thenReturn(List.of(manager, franchisee, resident));

        initializer(DEMO_PASSWORD).run(null);

        for (Account account : List.of(manager, franchisee, resident)) {
            assertThat(account.getPasswordHash()).startsWith("$2a$10$");
            assertThat(passwordEncoder.matches(DEMO_PASSWORD, account.getPasswordHash())).isTrue();
        }
        verify(accounts).saveAll(List.of(manager, franchisee, resident));
    }

    @Test
    void accountsNotMarkedAsDemoNeverGetTheDemoPasswordWhateverTheirEmail() {
        // Even if the query returned them: invited accounts, in the demo domain or not, and residents
        // that existed before V13 other than the three seeded ones are not demonstration accounts.
        Account invitedManager = Account.invitedManager(7L, "novo.gestor@exemplo.pt", NOW);
        Account invitedFranchisee = Account.invitedFranchisee(8L, "nova.franqueada@exemplo.pt", NOW);
        Account invitedInDemoDomain = Account.invitedManager(6L, "x@alocar.demo", NOW);
        Account otherResident = Account.resident(4L, "outro.residente@exemplo.pt", null, NOW);
        when(accounts.findByDemoTrueAndPasswordHashIsNull())
                .thenReturn(List.of(invitedManager, invitedFranchisee, invitedInDemoDomain, otherResident));

        initializer(DEMO_PASSWORD).run(null);

        for (Account account : List.of(invitedManager, invitedFranchisee, invitedInDemoDomain, otherResident)) {
            assertThat(account.getPasswordHash()).isNull();
        }
        verify(accounts).saveAll(List.of());
    }

    @Test
    @Requirement("SCRUM-361")
    void aDemoAccountWithAPendingActivationLinkIsLeftAlone() {
        // Someone was invited to it (or is being re-invited): the link, not the demo password, decides.
        Account manager = seededDemo(Account.invitedManager(5L, "gestor.acacias@alocar.demo", NOW));
        manager.startActivation("tokenhash", NOW.plusSeconds(3600));
        Account resident = seededDemo(Account.resident(1L, "tiago.mendes.1@exemplo.pt", null, NOW));
        when(accounts.findByDemoTrueAndPasswordHashIsNull()).thenReturn(List.of(manager, resident));

        initializer(DEMO_PASSWORD).run(null);

        assertThat(manager.isActive()).isFalse();
        assertThat(manager.getActivationTokenHash()).isEqualTo("tokenhash");
        assertThat(resident.isActive()).isTrue();
        verify(accounts).saveAll(List.of(resident));
    }

    @Test
    void accountsThatAlreadyHaveAPasswordAreLeftAlone() {
        // the query only returns accounts without a hash; the domain also refuses to overwrite one
        Account active = seededDemo(Account.resident(1L, "tiago.mendes.1@exemplo.pt", "existing-hash", NOW));
        when(accounts.findByDemoTrueAndPasswordHashIsNull()).thenReturn(List.of(active));

        initializer(DEMO_PASSWORD).run(null);

        assertThat(active.getPasswordHash()).isEqualTo("existing-hash");
    }

    @Test
    void withoutTheDemoPasswordNothingChanges() {
        initializer("").run(null);
        initializer(null).run(null);

        verifyNoInteractions(accounts);
    }

    @Test
    void demoPasswordMustFollowThePasswordPolicy() {
        assertThatThrownBy(() -> initializer("curta").run(null)).isInstanceOf(InvalidPasswordException.class);
        verify(accounts, never()).saveAll(any());
    }
}
