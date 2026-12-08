package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/** BR12: login with email and password; every failure gives the same answer (OWASP). */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");
    private static final String PASSWORD = "uma frase longa e secreta";

    @Mock
    private AccountRepository accounts;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private ResidentRepository residents;

    @Mock
    private SubfleetRepository subfleets;

    @Mock
    private FranchiseRepository franchises;

    private AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(accounts, passwordEncoder, residents, subfleets, franchises);
    }

    @Test
    void rightPasswordReturnsTheAccountAndTheEmailIsNormalised() {
        Account tiago = Account.resident(1L, "tiago.mendes.1@exemplo.pt", "hash", NOW);
        when(accounts.findByEmail("tiago.mendes.1@exemplo.pt")).thenReturn(Optional.of(tiago));
        when(passwordEncoder.matches(PASSWORD, "hash")).thenReturn(true);

        assertThat(service.login(" Tiago.Mendes.1@Exemplo.pt ", PASSWORD)).isSameAs(tiago);
    }

    @Test
    void unknownEmailIsRefusedWithTheGenericMessage() {
        when(accounts.findByEmail(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login("ninguem@exemplo.pt", PASSWORD))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Email ou password inválidos");
        // the hash is still checked against a dummy, so the answer takes about as long as a wrong password
        verify(passwordEncoder).matches(any(), any());
    }

    @Test
    void accountNotYetActivatedIsRefusedWithTheGenericMessage() {
        Account invited = Account.invitedManager(5L, "gestor.novo@exemplo.pt", NOW);
        when(accounts.findByEmail("gestor.novo@exemplo.pt")).thenReturn(Optional.of(invited));

        assertThatThrownBy(() -> service.login("gestor.novo@exemplo.pt", PASSWORD))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Email ou password inválidos");
    }

    @Test
    void wrongPasswordIsRefusedWithTheGenericMessage() {
        Account tiago = Account.resident(1L, "tiago.mendes.1@exemplo.pt", "hash", NOW);
        when(accounts.findByEmail("tiago.mendes.1@exemplo.pt")).thenReturn(Optional.of(tiago));
        when(passwordEncoder.matches("password errada e longa", "hash")).thenReturn(false);

        assertThatThrownBy(() -> service.login("tiago.mendes.1@exemplo.pt", "password errada e longa"))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Email ou password inválidos");
    }

    @Test
    void missingEmailOrPasswordIsRefusedWithTheGenericMessage() {
        assertThatThrownBy(() -> service.login(null, PASSWORD)).isInstanceOf(InvalidCredentialsException.class);
        assertThatThrownBy(() -> service.login("tiago.mendes.1@exemplo.pt", null))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void scopeNameIsTheResidentNameTheSubfleetNameTheCityOrTheNetwork() {
        Franchise valeDaRia = new Franchise("Vale da Ria");
        Subfleet acacias = new Subfleet(valeDaRia, "Residencial Quinta das Acácias");
        when(residents.findById(1L)).thenReturn(Optional.of(new Resident("Tiago Mendes", "t@exemplo.pt", acacias)));
        when(subfleets.findById(5L)).thenReturn(Optional.of(acacias));
        when(franchises.findById(9L)).thenReturn(Optional.of(valeDaRia));

        assertThat(service.scopeName(Account.resident(1L, "t@exemplo.pt", "h", NOW))).isEqualTo("Tiago Mendes");
        assertThat(service.scopeName(Account.invitedManager(5L, "g@exemplo.pt", NOW)))
                .isEqualTo("Residencial Quinta das Acácias");
        assertThat(service.scopeName(Account.invitedFranchisee(9L, "f@exemplo.pt", NOW))).isEqualTo("Vale da Ria");
    }

    @Test
    void unknownAccountIdIsNotFound() {
        when(accounts.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.account(99L)).isInstanceOf(NotFoundException.class);
    }
}
