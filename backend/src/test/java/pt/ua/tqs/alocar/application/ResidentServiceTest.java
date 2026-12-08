package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;
import pt.ua.tqs.alocar.domain.Role;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/** UC1 / US01: create an account through the residence's join link; BR12: with a password. */
@ExtendWith(MockitoExtension.class)
class ResidentServiceTest {

    @Mock
    private ResidentRepository residentRepository;

    @Mock
    private SubfleetRepository subfleetRepository;

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private static final String PASSWORD = "uma frase longa e secreta para o teste";
    private static final Instant NOW = Instant.parse("2026-11-23T10:00:00Z");

    private ResidentService service;

    private Subfleet riaNova;

    @BeforeEach
    void setUp() {
        service = new ResidentService(
                residentRepository,
                subfleetRepository,
                accountRepository,
                new PasswordPolicy(Set.of("palavrapassemuitocomum")),
                passwordEncoder,
                Clock.fixed(NOW, ZoneOffset.UTC));
        lenient().when(passwordEncoder.encode(PASSWORD)).thenReturn("bcrypt-hash");
        lenient().when(accountRepository.saveAndFlush(any(Account.class))).thenAnswer(call -> call.getArgument(0));
        riaNova = new Subfleet(new Franchise("Vale da Ria"), "Residência Ria Nova");
        lenient().when(subfleetRepository.findByJoinToken(riaNova.getJoinToken())).thenReturn(Optional.of(riaNova));
        lenient().when(residentRepository.saveAndFlush(any(Resident.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @Requirement("SCRUM-89")
    void residentWhoSignsUpThroughTheLinkBelongsToItsSubfleet() {
        Resident marta = service.signUp(riaNova.getJoinToken(), "Marta Lopes", "marta@exemplo.pt", PASSWORD);

        assertThat(marta.getSubfleet()).isSameAs(riaNova);
        assertThat(marta.getName()).isEqualTo("Marta Lopes");
        verify(residentRepository).saveAndFlush(marta);
    }

    @Test
    @Requirement("SCRUM-89")
    void unknownJoinLinkIsRefused() {
        when(subfleetRepository.findByJoinToken("link-que-nao-existe")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.signUp("link-que-nao-existe", "Marta Lopes", "marta@exemplo.pt", PASSWORD))
                .isInstanceOf(NotFoundException.class);
        verify(residentRepository, never()).saveAndFlush(any());
    }

    @Test
    @Requirement("SCRUM-89")
    void disabledJoinLinkIsRefused() {
        riaNova.disableJoinLink();

        assertThatThrownBy(() -> service.signUp(riaNova.getJoinToken(), "Marta Lopes", "marta@exemplo.pt", PASSWORD))
                .isInstanceOf(JoinLinkDisabledException.class);
        verify(residentRepository, never()).saveAndFlush(any());
    }

    /** BR2: one account, one subfleet; the email is compared in lower case. */
    @Test
    @Requirement("SCRUM-89")
    void br2EmailAlreadyRegisteredIsRefused() {
        when(residentRepository.existsByEmail("marta@exemplo.pt")).thenReturn(true);

        assertThatThrownBy(() -> service.signUp(riaNova.getJoinToken(), "Marta Lopes", " MARTA@exemplo.pt", PASSWORD))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("rule")
                .isEqualTo("BR2");
        verify(residentRepository, never()).saveAndFlush(any());
    }

    /** BR2: two sign-ups with the same email at the same moment both pass the check; the database decides. */
    @Test
    @Requirement("SCRUM-89")
    void br2ConcurrentSignUpWithTheSameEmailIsRefused() {
        when(residentRepository.saveAndFlush(any(Resident.class)))
                .thenThrow(new DataIntegrityViolationException("residents_email_key"));

        assertThatThrownBy(() -> service.signUp(riaNova.getJoinToken(), "Marta Lopes", "marta@exemplo.pt", PASSWORD))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("rule")
                .isEqualTo("BR2");
    }

    /** BR12: the resident's login account is created with the password hash, never the password. */
    @Test
    @Requirement({"SCRUM-89", "SCRUM-361"})
    void signUpCreatesTheResidentsAccountWithTheHashedPassword() {
        when(residentRepository.saveAndFlush(any(Resident.class))).thenAnswer(call -> {
            Resident saved = call.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 42L);
            return saved;
        });

        service.signUp(riaNova.getJoinToken(), "Marta Lopes", " Marta@Exemplo.pt", PASSWORD);

        ArgumentCaptor<Account> account = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).saveAndFlush(account.capture());
        assertThat(account.getValue().getRole()).isEqualTo(Role.RESIDENT);
        assertThat(account.getValue().getResidentId()).isEqualTo(42L);
        assertThat(account.getValue().getEmail()).isEqualTo("marta@exemplo.pt");
        assertThat(account.getValue().getPasswordHash()).isEqualTo("bcrypt-hash");
        assertThat(account.getValue().isActive()).isTrue();
    }

    @Test
    @Requirement({"SCRUM-89", "SCRUM-361"})
    void passwordRefusedByThePolicyCreatesNothing() {
        assertThatThrownBy(() -> service.signUp(riaNova.getJoinToken(), "Marta Lopes", "marta@exemplo.pt", "curta"))
                .isInstanceOf(InvalidPasswordException.class)
                .hasMessage("A password tem de ter pelo menos 15 caracteres");
        assertThatThrownBy(() -> service.signUp(
                        riaNova.getJoinToken(), "Marta Lopes", "marta@exemplo.pt", "PalavraPasseMuitoComum"))
                .isInstanceOf(InvalidPasswordException.class);
        assertThatThrownBy(() -> service.signUp(riaNova.getJoinToken(), "Marta Lopes", "marta@exemplo.pt", null))
                .isInstanceOf(InvalidPasswordException.class);
        verify(residentRepository, never()).saveAndFlush(any());
        verify(accountRepository, never()).saveAndFlush(any());
    }

    /** BR12: the email of another account (e.g. a manager) cannot be used by a new resident. */
    @Test
    @Requirement({"SCRUM-89", "SCRUM-361"})
    void emailOfAnotherAccountIsTaken() {
        when(accountRepository.existsByEmail("marta@exemplo.pt")).thenReturn(true);

        assertThatThrownBy(() -> service.signUp(riaNova.getJoinToken(), "Marta Lopes", "Marta@exemplo.pt", PASSWORD))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("rule")
                .isEqualTo(AccountService.EMAIL_TAKEN);
        verify(residentRepository, never()).saveAndFlush(any());
    }

    /** BR12: another account took the email between the check and the insert; the database decides. */
    @Test
    @Requirement({"SCRUM-89", "SCRUM-361"})
    void concurrentAccountWithTheSameEmailIsTaken() {
        when(accountRepository.saveAndFlush(any(Account.class)))
                .thenThrow(new DataIntegrityViolationException("accounts_email_key"));

        assertThatThrownBy(() -> service.signUp(riaNova.getJoinToken(), "Marta Lopes", "marta@exemplo.pt", PASSWORD))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("rule")
                .isEqualTo(AccountService.EMAIL_TAKEN);
    }
}
