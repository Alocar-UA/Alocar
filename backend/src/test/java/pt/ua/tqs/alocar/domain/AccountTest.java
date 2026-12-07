package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class AccountTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");

    @Test
    void emailIsStoredLowercaseAndTrimmed() {
        Account account = Account.resident(1L, "  Rita.Faria@Exemplo.PT ", "hash", NOW);
        assertThat(account.getEmail()).isEqualTo("rita.faria@exemplo.pt");
        assertThat(account.getRole()).isEqualTo(Role.RESIDENT);
        assertThat(account.getResidentId()).isEqualTo(1L);
    }

    @Test
    void invitedAccountIsNotActive() {
        Account manager = Account.invitedManager(5L, "gestor@alocar.demo", NOW);
        assertThat(manager.isActive()).isFalse();
        assertThat(manager.getRole()).isEqualTo(Role.MANAGER);
        assertThat(manager.getSubfleetId()).isEqualTo(5L);
        Account franchisee = Account.invitedFranchisee(6L, "franqueado@alocar.demo", NOW);
        assertThat(franchisee.isActive()).isFalse();
        assertThat(franchisee.getRole()).isEqualTo(Role.FRANCHISEE);
        assertThat(franchisee.getFranchiseId()).isEqualTo(6L);
    }

    @Test
    void activateSetsPasswordAndClearsToken() {
        Account account = Account.invitedManager(5L, "gestor@alocar.demo", NOW);
        account.startActivation("tokenhash", NOW.plus(Duration.ofHours(24)));
        assertThat(account.canActivateAt(NOW)).isTrue();
        account.activate("newhash", NOW);
        assertThat(account.isActive()).isTrue();
        assertThat(account.getPasswordHash()).isEqualTo("newhash");
        assertThat(account.getActivationExpiresAt()).isNull();
        assertThat(account.canActivateAt(NOW)).isFalse();
    }

    @Test
    void activateAfterExpiryFails() {
        Instant expires = NOW.plus(Duration.ofHours(24));
        Account late = Account.invitedManager(5L, "a@alocar.demo", NOW);
        late.startActivation("t", expires);
        assertThatThrownBy(() -> late.activate("h", expires)).isInstanceOf(IllegalStateException.class);
        Account ok = Account.invitedManager(5L, "b@alocar.demo", NOW);
        ok.startActivation("t", expires);
        assertThatCode(() -> ok.activate("h", expires.minusSeconds(1))).doesNotThrowAnyException();
    }

    @Test
    void activateTwiceFails() {
        Account account = Account.invitedManager(5L, "gestor@alocar.demo", NOW);
        account.startActivation("t", NOW.plus(Duration.ofHours(24)));
        account.activate("h", NOW);
        assertThatThrownBy(() -> account.activate("h2", NOW)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void activateWithoutLinkFails() {
        Account account = Account.invitedManager(5L, "gestor@alocar.demo", NOW);
        assertThatThrownBy(() -> account.activate("h", NOW)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void demoPasswordIsOnlySetOnAnAccountWithoutOne() {
        Account demo = Account.invitedManager(5L, "gestor.acacias@alocar.demo", NOW);
        demo.applyDemoPassword("demohash");
        assertThat(demo.isActive()).isTrue();
        assertThat(demo.getPasswordHash()).isEqualTo("demohash");
        assertThatThrownBy(() -> demo.applyDemoPassword("otherhash")).isInstanceOf(IllegalStateException.class);
        assertThat(demo.getPasswordHash()).isEqualTo("demohash");
    }

    @Test
    void demoPasswordConsumesAPendingActivationLink() {
        Account demo = Account.invitedManager(5L, "gestor.acacias@alocar.demo", NOW);
        demo.startActivation("tokenhash", NOW.plus(Duration.ofHours(24)));
        demo.applyDemoPassword("demohash");
        assertThat(demo.getActivationTokenHash()).isNull();
        assertThat(demo.getActivationExpiresAt()).isNull();
        assertThat(demo.canActivateAt(NOW)).isFalse();
    }

    @Test
    void anActiveAccountIsNotActivatedAgainEvenWithAValidLink() {
        Account account = Account.resident(1L, "rita.faria@exemplo.pt", "hash", NOW);
        account.startActivation("t", NOW.plus(Duration.ofHours(24)));
        assertThatThrownBy(() -> account.activate("h2", NOW)).isInstanceOf(IllegalStateException.class);
        assertThat(account.getPasswordHash()).isEqualTo("hash");
    }

    @Test
    void accountsCreatedByTheApplicationAreNeverDemoAccounts() {
        assertThat(Account.resident(1L, "r@alocar.demo", "hash", NOW).isDemo()).isFalse();
        assertThat(Account.invitedManager(5L, "g@alocar.demo", NOW).isDemo()).isFalse();
        assertThat(Account.invitedFranchisee(6L, "f@alocar.demo", NOW).isDemo()).isFalse();
    }

    @Test
    void invitedAccountCanChangeItsEmailBeforeActivation() {
        Account account = Account.invitedManager(5L, "gestor@alocar.demo", NOW);
        account.changeInvitedEmail("  Outro.Gestor@Exemplo.PT ");
        assertThat(account.getEmail()).isEqualTo("outro.gestor@exemplo.pt");
    }

    @Test
    void activeAccountCannotChangeItsEmailByInvitation() {
        Account account = Account.invitedManager(5L, "gestor@alocar.demo", NOW);
        account.startActivation("t", NOW.plus(Duration.ofHours(24)));
        account.activate("h", NOW);
        assertThatThrownBy(() -> account.changeInvitedEmail("outro@alocar.demo"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(account.getEmail()).isEqualTo("gestor@alocar.demo");
    }

    @Test
    void startActivationKeepsOnlyTheHashOfTheNewLink() {
        Account account = Account.invitedManager(5L, "gestor@alocar.demo", NOW);
        account.startActivation("first", NOW.plus(Duration.ofHours(24)));
        account.startActivation("second", NOW.plus(Duration.ofHours(25)));
        assertThat(account.getActivationTokenHash()).isEqualTo("second");
    }

    @Test
    @Requirement("SCRUM-361")
    void reInvitingADemoAccountToAnotherEmailMakesItAnOrdinaryAccount() {
        Account demo = Account.invitedManager(5L, "gestor.acacias@alocar.demo", NOW);
        ReflectionTestUtils.setField(demo, "demo", true);

        demo.changeInvitedEmail("gestora.real@exemplo.pt");

        assertThat(demo.isDemo()).isFalse();
    }
}
