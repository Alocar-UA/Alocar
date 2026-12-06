package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/** UC8 / US10: the franchisee creates subfleets and manages their join links. */
@ExtendWith(MockitoExtension.class)
class SubfleetServiceTest {

    private static final long VALE_DA_RIA = 1L;
    private static final long RIA_NOVA = 10L;

    @Mock
    private FranchiseRepository franchiseRepository;

    @Mock
    private SubfleetRepository subfleetRepository;

    @InjectMocks
    private SubfleetService service;

    private Franchise valeDaRia;

    @BeforeEach
    void setUp() {
        valeDaRia = new Franchise("Vale da Ria");
        lenient().when(franchiseRepository.findById(VALE_DA_RIA)).thenReturn(Optional.of(valeDaRia));
        lenient().when(franchiseRepository.existsById(VALE_DA_RIA)).thenReturn(true);
        lenient().when(subfleetRepository.saveAndFlush(any(Subfleet.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @Requirement("SCRUM-98")
    void newSubfleetBelongsToTheFranchiseAndHasAnActiveJoinLink() {
        Subfleet riaNova = service.create(VALE_DA_RIA, "Residência Ria Nova");

        assertThat(riaNova.getFranchise()).isSameAs(valeDaRia);
        assertThat(riaNova.getName()).isEqualTo("Residência Ria Nova");
        assertThat(riaNova.isJoinLinkActive()).isTrue();
        verify(subfleetRepository).saveAndFlush(riaNova);
    }

    @Test
    @Requirement("SCRUM-98")
    void subfleetOfAnUnknownFranchiseIsNotCreated() {
        when(franchiseRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(99L, "Residência Ria Nova")).isInstanceOf(NotFoundException.class);
        verify(subfleetRepository, never()).saveAndFlush(any());
    }

    /** The name is compared after trimming, as the subfleet stores it. */
    @Test
    @Requirement("SCRUM-98")
    void nameAlreadyUsedInTheFranchiseIsRefused() {
        when(subfleetRepository.existsByFranchiseIdAndName(VALE_DA_RIA, "Residência Ria Nova"))
                .thenReturn(true);

        assertThatThrownBy(() -> service.create(VALE_DA_RIA, " Residência Ria Nova "))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("rule")
                .isEqualTo(SubfleetService.NAME_TAKEN);
        verify(subfleetRepository, never()).saveAndFlush(any());
    }

    /** Two franchisee requests with the same name both pass the check; the database decides. */
    @Test
    @Requirement("SCRUM-98")
    void concurrentCreationWithTheSameNameIsRefused() {
        when(subfleetRepository.saveAndFlush(any(Subfleet.class)))
                .thenThrow(violationOf("subfleets_franchise_name_key"));

        assertThatThrownBy(() -> service.create(VALE_DA_RIA, "Residência Ria Nova"))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("rule")
                .isEqualTo(SubfleetService.NAME_TAKEN);
    }

    /** Only the unique name constraint means the name is taken; other failures are not hidden. */
    @Test
    @Requirement("SCRUM-98")
    void violationOfAnotherConstraintIsNotReportedAsNameTaken() {
        DataIntegrityViolationException otherConstraint = violationOf("subfleets_franchise_id_fkey");
        when(subfleetRepository.saveAndFlush(any(Subfleet.class))).thenThrow(otherConstraint);

        assertThatThrownBy(() -> service.create(VALE_DA_RIA, "Residência Ria Nova")).isSameAs(otherConstraint);
    }

    /** E.g. a name longer than the column when the service is called without the web validation. */
    @Test
    @Requirement("SCRUM-98")
    void integrityFailureWithoutAConstraintIsNotReportedAsNameTaken() {
        DataIntegrityViolationException tooLong =
                new DataIntegrityViolationException("value too long for type character varying(100)");
        when(subfleetRepository.saveAndFlush(any(Subfleet.class))).thenThrow(tooLong);

        assertThatThrownBy(() -> service.create(VALE_DA_RIA, "Residência Ria Nova")).isSameAs(tooLong);
    }

    @Test
    @Requirement("SCRUM-98")
    void listsTheSubfleetsOfTheFranchise() {
        Subfleet riaNova = new Subfleet(valeDaRia, "Residência Ria Nova");
        when(subfleetRepository.findByFranchiseIdOrderByNameAsc(VALE_DA_RIA)).thenReturn(List.of(riaNova));

        assertThat(service.list(VALE_DA_RIA)).containsExactly(riaNova);
    }

    @Test
    @Requirement("SCRUM-98")
    void subfleetsOfAnUnknownFranchiseAreNotFound() {
        when(franchiseRepository.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> service.list(99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @Requirement("SCRUM-98")
    void generatingAJoinLinkReplacesTheToken() {
        Subfleet riaNova = new Subfleet(valeDaRia, "Residência Ria Nova");
        String previous = riaNova.getJoinToken();
        when(subfleetRepository.findByIdForUpdate(RIA_NOVA)).thenReturn(Optional.of(riaNova));

        Subfleet result = service.generateJoinLink(RIA_NOVA);

        assertThat(result.getJoinToken()).isNotEqualTo(previous);
        assertThat(result.isJoinLinkActive()).isTrue();
    }

    @Test
    @Requirement("SCRUM-98")
    void disablingTheJoinLinkClosesSignUp() {
        Subfleet riaNova = new Subfleet(valeDaRia, "Residência Ria Nova");
        when(subfleetRepository.findByIdForUpdate(RIA_NOVA)).thenReturn(Optional.of(riaNova));

        service.disableJoinLink(RIA_NOVA);

        assertThat(riaNova.isJoinLinkActive()).isFalse();
    }

    @Test
    @Requirement("SCRUM-98")
    void joinLinkOfAnUnknownSubfleetIsNotFound() {
        when(subfleetRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.generateJoinLink(99L)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.disableJoinLink(99L)).isInstanceOf(NotFoundException.class);
    }

    /** What Spring throws when PostgreSQL refuses the insert because of the given constraint. */
    private static DataIntegrityViolationException violationOf(String constraint) {
        SQLException refused = new SQLException("violates constraint \"" + constraint + "\"", "23505");
        return new DataIntegrityViolationException(
                "could not execute statement", new ConstraintViolationException("insert", refused, constraint));
    }
}
