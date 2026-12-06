package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/** UC1 / US01: create an account through the residence's join link. */
@ExtendWith(MockitoExtension.class)
class ResidentServiceTest {

    @Mock
    private ResidentRepository residentRepository;

    @Mock
    private SubfleetRepository subfleetRepository;

    @InjectMocks
    private ResidentService service;

    private Subfleet riaNova;

    @BeforeEach
    void setUp() {
        riaNova = new Subfleet(new Franchise("Vale da Ria"), "Residência Ria Nova");
        lenient().when(subfleetRepository.findByJoinToken(riaNova.getJoinToken())).thenReturn(Optional.of(riaNova));
        lenient().when(residentRepository.saveAndFlush(any(Resident.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @Requirement("SCRUM-89")
    void residentWhoSignsUpThroughTheLinkBelongsToItsSubfleet() {
        Resident marta = service.signUp(riaNova.getJoinToken(), "Marta Lopes", "marta@exemplo.pt");

        assertThat(marta.getSubfleet()).isSameAs(riaNova);
        assertThat(marta.getName()).isEqualTo("Marta Lopes");
        verify(residentRepository).saveAndFlush(marta);
    }

    @Test
    @Requirement("SCRUM-89")
    void unknownJoinLinkIsRefused() {
        when(subfleetRepository.findByJoinToken("link-que-nao-existe")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.signUp("link-que-nao-existe", "Marta Lopes", "marta@exemplo.pt"))
                .isInstanceOf(NotFoundException.class);
        verify(residentRepository, never()).saveAndFlush(any());
    }

    @Test
    @Requirement("SCRUM-89")
    void disabledJoinLinkIsRefused() {
        riaNova.disableJoinLink();

        assertThatThrownBy(() -> service.signUp(riaNova.getJoinToken(), "Marta Lopes", "marta@exemplo.pt"))
                .isInstanceOf(JoinLinkDisabledException.class);
        verify(residentRepository, never()).saveAndFlush(any());
    }

    /** BR2: one account, one subfleet; the email is compared in lower case. */
    @Test
    @Requirement("SCRUM-89")
    void br2EmailAlreadyRegisteredIsRefused() {
        when(residentRepository.existsByEmail("marta@exemplo.pt")).thenReturn(true);

        assertThatThrownBy(() -> service.signUp(riaNova.getJoinToken(), "Marta Lopes", " MARTA@exemplo.pt"))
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

        assertThatThrownBy(() -> service.signUp(riaNova.getJoinToken(), "Marta Lopes", "marta@exemplo.pt"))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("rule")
                .isEqualTo("BR2");
    }
}
