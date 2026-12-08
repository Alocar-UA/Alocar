package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.OptimisticLockException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Role;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/** BR12 / US16: invitations with single-use activation links valid for 24 hours. */
@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");
    private static final String PASSWORD = "uma frase longa e secreta";
    private static final String COMMON = "palavrapassecomum";
    private static final Long SUBFLEET_ID = 5L;
    private static final Long FRANCHISE_ID = 9L;

    @Mock
    private AccountRepository accounts;

    @Mock
    private FranchiseRepository franchises;

    @Mock
    private SubfleetRepository subfleets;

    @Mock
    private PasswordEncoder passwordEncoder;

    private final MutableClock clock = new MutableClock(NOW, ZoneId.of("Europe/Lisbon"));
    private final List<Account> stored = new ArrayList<>();
    private AccountService service;

    @BeforeEach
    void setUp() {
        service = new AccountService(
                accounts,
                franchises,
                subfleets,
                new PasswordPolicy(Set.of(COMMON)),
                passwordEncoder,
                new ActivationTokens(),
                clock);
        // A tiny in-memory store behind the repository mock.
        lenient().when(accounts.saveAndFlush(any(Account.class))).thenAnswer(inv -> store(inv.getArgument(0)));
        lenient().when(accounts.save(any(Account.class))).thenAnswer(inv -> store(inv.getArgument(0)));
        lenient().when(accounts.findByActivationTokenHash(anyString())).thenAnswer(inv -> stored.stream()
                .filter(a -> inv.getArgument(0).equals(a.getActivationTokenHash()))
                .findFirst());
        lenient().when(accounts.existsByEmail(anyString())).thenAnswer(inv -> stored.stream()
                .anyMatch(a -> a.getEmail().equals(inv.getArgument(0))));
        lenient().when(accounts.findBySubfleetIdAndRole(SUBFLEET_ID, Role.MANAGER)).thenAnswer(inv -> stored.stream()
                .filter(a -> a.getRole() == Role.MANAGER)
                .findFirst());
        lenient().when(passwordEncoder.encode(anyString())).thenAnswer(inv -> "hash:" + inv.getArgument(0));
        Subfleet subfleet = new Subfleet(new Franchise("Vale da Ria"), "Residência Maré");
        lenient().when(subfleets.findByIdForUpdate(SUBFLEET_ID)).thenReturn(Optional.of(subfleet));
    }

    private Account store(Account account) {
        if (!stored.contains(account)) {
            stored.add(account);
        }
        return account;
    }

    @Test
    void invitationCreatesAnAccountToActivateThatExpiresIn24Hours() {
        Invitation invitation = service.inviteManager(SUBFLEET_ID, " Gestor.Mare@Exemplo.PT ");

        Account account = invitation.account();
        assertThat(account.isActive()).isFalse();
        assertThat(account.getRole()).isEqualTo(Role.MANAGER);
        assertThat(account.getSubfleetId()).isEqualTo(SUBFLEET_ID);
        assertThat(account.getEmail()).isEqualTo("gestor.mare@exemplo.pt");
        assertThat(account.getActivationExpiresAt()).isEqualTo(NOW.plus(Duration.ofHours(24)));
        assertThat(invitation.activationToken()).matches("[A-Za-z0-9_-]{43}");
        // only the hash is kept
        assertThat(account.getActivationTokenHash()).isEqualTo(ActivationTokens.hash(invitation.activationToken()));
        assertThat(stored).containsExactly(account);
    }

    @Test
    void activatingWithinTheDeadlineActivatesTheAccount() {
        Invitation invitation = service.inviteManager(SUBFLEET_ID, "gestor.mare@exemplo.pt");
        clock.advanceMinutes(24 * 60 - 1);

        service.activate(invitation.activationToken(), PASSWORD);

        assertThat(invitation.account().isActive()).isTrue();
        assertThat(invitation.account().getPasswordHash()).isEqualTo("hash:" + PASSWORD);
    }

    @Test
    void activatingAt24HoursIsRefusedAsAnInvalidLink() {
        Invitation invitation = service.inviteManager(SUBFLEET_ID, "gestor.mare@exemplo.pt");
        clock.advanceMinutes(24 * 60);

        assertThatThrownBy(() -> service.activate(invitation.activationToken(), PASSWORD))
                .isInstanceOf(ActivationLinkInvalidException.class)
                .hasMessage("O link de ativação é inválido ou expirou");
        assertThat(invitation.account().isActive()).isFalse();
    }

    @Test
    void activatingTwiceIsRefusedTheSecondTime() {
        Invitation invitation = service.inviteManager(SUBFLEET_ID, "gestor.mare@exemplo.pt");
        service.activate(invitation.activationToken(), PASSWORD);

        assertThatThrownBy(() -> service.activate(invitation.activationToken(), "outra frase longa e secreta"))
                .isInstanceOf(ActivationLinkInvalidException.class);
        assertThat(invitation.account().getPasswordHash()).isEqualTo("hash:" + PASSWORD);
    }

    @Test
    void activatingAnAccountThatIsAlreadyActiveIsAnInvalidLink() {
        Account active = Account.resident(1L, "rita.faria.2@exemplo.pt", "existing-hash", NOW);
        String token = new ActivationTokens().newToken();
        active.startActivation(ActivationTokens.hash(token), NOW.plus(Duration.ofHours(24)));
        stored.add(active);

        assertThatThrownBy(() -> service.activate(token, PASSWORD))
                .isInstanceOf(ActivationLinkInvalidException.class)
                .hasMessage("O link de ativação é inválido ou expirou");
        assertThat(active.getPasswordHash()).isEqualTo("existing-hash");
    }

    @Test
    void anActivationThatLosesARaceIsAnInvalidLink() {
        Invitation invitation = service.inviteManager(SUBFLEET_ID, "gestor.mare@exemplo.pt");
        when(accounts.saveAndFlush(any(Account.class)))
                .thenThrow(new ObjectOptimisticLockingFailureException(Account.class, 1L))
                .thenThrow(new OptimisticLockException("stale"));

        for (int attempt = 0; attempt < 2; attempt++) {
            assertThatThrownBy(() -> service.activate(invitation.activationToken(), PASSWORD))
                    .isInstanceOf(ActivationLinkInvalidException.class)
                    .hasMessage("O link de ativação é inválido ou expirou");
        }
    }

    @Test
    void anInvitationThatLosesARaceAsksToTryAgain() {
        service.inviteManager(SUBFLEET_ID, "gestor.mare@exemplo.pt");
        when(accounts.saveAndFlush(any(Account.class)))
                .thenThrow(new ObjectOptimisticLockingFailureException(Account.class, 1L))
                .thenThrow(new OptimisticLockException("stale"));

        for (int attempt = 0; attempt < 2; attempt++) {
            assertThatThrownBy(() -> service.inviteManager(SUBFLEET_ID, "outro.gestor@exemplo.pt"))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessage("A conta foi alterada entretanto; tente de novo")
                    .extracting(e -> ((BusinessRuleException) e).getRule())
                    .isEqualTo("ACCOUNT_CHANGED");
        }
    }

    @Test
    void unknownOrMissingTokenIsAnInvalidLink() {
        assertThatThrownBy(() -> service.activate("token-que-nao-existe", PASSWORD))
                .isInstanceOf(ActivationLinkInvalidException.class);
        assertThatThrownBy(() -> service.activate(null, PASSWORD)).isInstanceOf(ActivationLinkInvalidException.class);
    }

    @Test
    void reinvitingGivesANewLinkThatReplacesThePreviousOneAndMayChangeTheEmail() {
        Invitation first = service.inviteManager(SUBFLEET_ID, "gestor.mare@exemplo.pt");
        clock.advanceMinutes(60);

        Invitation second = service.inviteManager(SUBFLEET_ID, "outro.gestor@exemplo.pt");

        assertThat(second.account()).isSameAs(first.account());
        assertThat(second.activationToken()).isNotEqualTo(first.activationToken());
        assertThat(second.account().getEmail()).isEqualTo("outro.gestor@exemplo.pt");
        assertThat(second.account().getActivationExpiresAt()).isEqualTo(NOW.plus(Duration.ofHours(25)));
        assertThatThrownBy(() -> service.activate(first.activationToken(), PASSWORD))
                .isInstanceOf(ActivationLinkInvalidException.class);
        service.activate(second.activationToken(), PASSWORD);
        assertThat(second.account().isActive()).isTrue();
    }

    @Test
    void reinvitingWithTheSameEmailIsNotATakenEmail() {
        service.inviteManager(SUBFLEET_ID, "gestor.mare@exemplo.pt");

        Invitation again = service.inviteManager(SUBFLEET_ID, "Gestor.Mare@exemplo.pt");

        assertThat(again.account().getEmail()).isEqualTo("gestor.mare@exemplo.pt");
    }

    @Test
    void reinvitingAnActiveAccountIsRefused() {
        Invitation invitation = service.inviteManager(SUBFLEET_ID, "gestor.mare@exemplo.pt");
        service.activate(invitation.activationToken(), PASSWORD);

        assertThatThrownBy(() -> service.inviteManager(SUBFLEET_ID, "gestor.mare@exemplo.pt"))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).getRule())
                .isEqualTo("ACCOUNT_ALREADY_ACTIVE");
    }

    @Test
    void weakPasswordIsRefusedAndTheAccountStaysToActivate() {
        Invitation invitation = service.inviteManager(SUBFLEET_ID, "gestor.mare@exemplo.pt");

        assertThatThrownBy(() -> service.activate(invitation.activationToken(), "curta"))
                .isInstanceOf(InvalidPasswordException.class);
        assertThatThrownBy(() -> service.activate(invitation.activationToken(), COMMON))
                .isInstanceOf(InvalidPasswordException.class);

        assertThat(invitation.account().isActive()).isFalse();
        assertThat(invitation.account().canActivateAt(clock.instant())).isTrue();
        verify(passwordEncoder, never()).encode(anyString());
    }

    @Test
    void invitingWithAnEmailOfAnotherAccountIsRefused() {
        stored.add(Account.resident(1L, "tiago.mendes.1@exemplo.pt", "h", NOW));

        assertThatThrownBy(() -> service.inviteManager(SUBFLEET_ID, "Tiago.Mendes.1@exemplo.pt"))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).getRule())
                .isEqualTo("EMAIL_TAKEN");
    }

    @Test
    void reinvitingWithAnEmailOfAnotherAccountIsRefused() {
        Invitation invitation = service.inviteManager(SUBFLEET_ID, "gestor.mare@exemplo.pt");
        stored.add(Account.resident(1L, "tiago.mendes.1@exemplo.pt", "h", NOW));

        assertThatThrownBy(() -> service.inviteManager(SUBFLEET_ID, "tiago.mendes.1@exemplo.pt"))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).getRule())
                .isEqualTo("EMAIL_TAKEN");
        assertThat(invitation.account().getEmail()).isEqualTo("gestor.mare@exemplo.pt");
    }

    @Test
    void emailTakenByAConcurrentInvitationIsRefused() {
        when(accounts.saveAndFlush(any(Account.class))).thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThatThrownBy(() -> service.inviteManager(SUBFLEET_ID, "gestor.mare@exemplo.pt"))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).getRule())
                .isEqualTo("EMAIL_TAKEN");
    }

    @Test
    void invitingTheManagerOfAnUnknownSubfleetIsNotFound() {
        when(subfleets.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.inviteManager(99L, "gestor.mare@exemplo.pt"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void invitingTheFranchiseeOfAFranchiseWithoutOneCreatesTheAccount() {
        when(franchises.findByIdForUpdate(FRANCHISE_ID)).thenReturn(Optional.of(new Franchise("Porto Sereno")));
        when(accounts.findByFranchiseIdAndRole(FRANCHISE_ID, Role.FRANCHISEE)).thenReturn(Optional.empty());

        Invitation invitation = service.inviteFranchisee(FRANCHISE_ID, "titular@porto.exemplo");

        assertThat(invitation.account().getRole()).isEqualTo(Role.FRANCHISEE);
        assertThat(invitation.account().getFranchiseId()).isEqualTo(FRANCHISE_ID);
        assertThat(invitation.account().getActivationExpiresAt()).isEqualTo(NOW.plus(Duration.ofHours(24)));
    }

    @Test
    void reinvitingAnActiveFranchiseeIsRefused() {
        Account active = Account.invitedFranchisee(FRANCHISE_ID, "franqueado@exemplo.pt", NOW);
        active.applyDemoPassword("h");
        when(franchises.findByIdForUpdate(FRANCHISE_ID)).thenReturn(Optional.of(new Franchise("Vale da Ria")));
        when(accounts.findByFranchiseIdAndRole(FRANCHISE_ID, Role.FRANCHISEE)).thenReturn(Optional.of(active));

        assertThatThrownBy(() -> service.inviteFranchisee(FRANCHISE_ID, "novo@exemplo.pt"))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).getRule())
                .isEqualTo("ACCOUNT_ALREADY_ACTIVE");
    }

    @Test
    void invitingTheFranchiseeOfAnUnknownFranchiseIsNotFound() {
        when(franchises.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.inviteFranchisee(99L, "titular@exemplo.pt"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void registeringAFranchiseCreatesItAndInvitesItsHolder() {
        when(franchises.existsByCityIgnoreCase("Lagoa Serena")).thenReturn(false);
        when(franchises.saveAndFlush(any(Franchise.class))).thenAnswer(inv -> inv.getArgument(0));

        AccountService.RegisteredFranchise registered =
                service.registerFranchise("  Lagoa Serena ", "titular@lagoa.exemplo");

        assertThat(registered.franchise().getCity()).isEqualTo("Lagoa Serena");
        Account holder = registered.invitation().account();
        assertThat(holder.getRole()).isEqualTo(Role.FRANCHISEE);
        assertThat(holder.getEmail()).isEqualTo("titular@lagoa.exemplo");
        assertThat(holder.isActive()).isFalse();
        assertThat(holder.getActivationExpiresAt()).isEqualTo(NOW.plus(Duration.ofHours(24)));
        assertThat(holder.getActivationTokenHash())
                .isEqualTo(ActivationTokens.hash(registered.invitation().activationToken()));
    }

    @Test
    void registeringAnExistingCityIsRefused() {
        when(franchises.existsByCityIgnoreCase("Vale da Ria")).thenReturn(true);

        assertThatThrownBy(() -> service.registerFranchise("Vale da Ria", "titular@exemplo.pt"))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).getRule())
                .isEqualTo("CITY_TAKEN");
        verify(franchises, never()).saveAndFlush(any());
    }

    @Test
    void registeringACityTakenByAConcurrentRequestIsRefused() {
        when(franchises.existsByCityIgnoreCase("Lagoa Serena")).thenReturn(false);
        when(franchises.saveAndFlush(any(Franchise.class))).thenThrow(new DataIntegrityViolationException("dup"));

        assertThatThrownBy(() -> service.registerFranchise("Lagoa Serena", "titular@lagoa.exemplo"))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).getRule())
                .isEqualTo("CITY_TAKEN");
    }

    @Test
    void registeringAFranchiseWithATakenEmailIsRefusedBeforeCreatingIt() {
        stored.add(Account.resident(1L, "tiago.mendes.1@exemplo.pt", "h", NOW));
        when(franchises.existsByCityIgnoreCase("Lagoa Serena")).thenReturn(false);

        assertThatThrownBy(() -> service.registerFranchise("Lagoa Serena", "tiago.mendes.1@exemplo.pt"))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).getRule())
                .isEqualTo("EMAIL_TAKEN");
        verify(franchises, never()).saveAndFlush(any());
    }
}
