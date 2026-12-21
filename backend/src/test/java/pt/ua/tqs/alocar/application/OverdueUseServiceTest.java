package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.LateReturnPolicy;
import pt.ua.tqs.alocar.domain.Payment;
import pt.ua.tqs.alocar.domain.PaymentKind;
import pt.ua.tqs.alocar.domain.PaymentRepository;
import pt.ua.tqs.alocar.domain.PaymentStatus;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

/**
 * US12 (decided by the PO on 13/12/2026): the franchisee's alert list shows a scooter not returned 48 h after the
 * expected end («Não devolvida», may be declared lost) and, for 14 days after it was declared lost, the
 * use whose loss fine may still be waived. The manager of the residence sees the same, read only.
 */
@ExtendWith(MockitoExtension.class)
class OverdueUseServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");
    private static final LateReturnPolicy POLICY =
            new LateReturnPolicy(5_000, Duration.ofHours(48), 30_000, Duration.ofDays(14));

    @Mock
    private UseRepository uses;

    @Mock
    private PaymentRepository payments;

    @Mock
    private FranchiseRepository franchises;

    @Mock
    private SubfleetRepository subfleets;

    private Use notReturned;
    private Use lost;
    private Use waiting;
    private OverdueUseService service;

    @BeforeEach
    void setUp() {
        Subfleet acacias = withId(new Subfleet(new Franchise("Vale da Ria"), "Residencial Quinta das Acácias"), 1L);
        Hub hub = withId(new Hub("Hub Bloco A", "A", 8, acacias, null, null), 10L);
        Resident tiago = withId(new Resident("Tiago Mendes", "tiago.mendes@exemplo.pt", acacias), 100L);
        Scooter tr001 = withId(new Scooter("TR-001", hub, ScooterStatus.AVAILABLE), 1000L);
        tr001.pickUp();
        // Expected back at 08:00 on the 24th: 52 h late now.
        notReturned = withId(new Use(tiago, tr001, Instant.parse("2026-11-24T07:00:00Z"), 60, 300), 5L);
        Scooter tr002 = withId(new Scooter("TR-002", hub, ScooterStatus.AVAILABLE), 1001L);
        tr002.pickUp();
        // Expected back at 09:00 on the 20th, declared lost 49 h later.
        lost = withId(new Use(tiago, tr002, Instant.parse("2026-11-20T08:00:00Z"), 60, 300), 6L);
        tr002.declareLost();
        lost.declareLost(Instant.parse("2026-11-22T10:00:00Z"), 5_000);
        Scooter tr006 = withId(new Scooter("TR-006", hub, ScooterStatus.AVAILABLE), 1002L);
        tr006.pickUp();
        // Declared lost on the 21st; its loss fine was waived, but the hub had no place for it.
        waiting = withId(new Use(tiago, tr006, Instant.parse("2026-11-19T08:00:00Z"), 60, 300), 7L);
        tr006.declareLost();
        waiting.declareLost(Instant.parse("2026-11-21T10:00:00Z"), 5_000);
        lenient().when(franchises.existsById(7L)).thenReturn(true);
        lenient().when(subfleets.existsById(1L)).thenReturn(true);
        service = new OverdueUseService(
                uses, payments, franchises, subfleets, POLICY, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @Requirement("SCRUM-100")
    void theFranchiseSeesTheScootersNotReturnedFor48HoursAndTheLossFinesItMayStillWaive() {
        when(uses.findNotReturnedOfFranchise(7L, NOW.minus(Duration.ofHours(48)))).thenReturn(List.of(notReturned));
        when(uses.findLostOfFranchise(
                        7L, NOW.minus(Duration.ofDays(14)), PaymentKind.LOSS, List.of(PaymentStatus.PAID, PaymentStatus.DECLINED)))
                .thenReturn(List.of(lost));

        List<OverdueUse> overdue = service.ofFranchise(7L);

        assertThat(overdue).extracting(OverdueUse::use).containsExactly(notReturned, lost);
        assertThat(overdue.get(0).lateMinutes()).isEqualTo(52 * 60);
        assertThat(overdue.get(0).lossFineWaivableUntil()).isNull();
        assertThat(overdue.get(1).lateMinutes()).isEqualTo(49 * 60);
        assertThat(overdue.get(1).lossFineWaivableUntil()).isEqualTo(Instant.parse("2026-12-06T10:00:00Z"));
    }

    @Test
    @Requirement("SCRUM-100")
    void theManagerSeesThoseOfTheirResidence() {
        when(uses.findNotReturnedOfSubfleet(1L, NOW.minus(Duration.ofHours(48)))).thenReturn(List.of(notReturned));
        when(uses.findLostOfSubfleet(
                        1L, NOW.minus(Duration.ofDays(14)), PaymentKind.LOSS, List.of(PaymentStatus.PAID, PaymentStatus.DECLINED)))
                .thenReturn(List.of());

        assertThat(service.ofSubfleet(1L)).extracting(OverdueUse::use).containsExactly(notReturned);
    }

    /** SCRUM-1019: a waived loss whose scooter found no place at its hub stays listed until it is put back. */
    @Test
    @Requirement("SCRUM-100")
    void aScooterWhoseLossFineWasWaivedStaysListedUntilItsHubHasAPlace() {
        List<PaymentStatus> waived = List.of(PaymentStatus.REFUNDED, PaymentStatus.WAIVED);
        when(uses.findWaitingForAPlaceOfFranchise(7L, PaymentKind.LOSS, waived, ScooterStatus.RETIRED))
                .thenReturn(List.of(waiting));
        when(uses.findWaitingForAPlaceOfSubfleet(1L, PaymentKind.LOSS, waived, ScooterStatus.RETIRED))
                .thenReturn(List.of(waiting));

        OverdueUse ofFranchise = service.ofFranchise(7L).get(0);

        assertThat(ofFranchise.use()).isSameAs(waiting);
        assertThat(ofFranchise.lossFineWaived()).isTrue();
        assertThat(ofFranchise.lossFineWaivableUntil()).isNull();
        assertThat(service.ofSubfleet(1L)).extracting(OverdueUse::lossFineWaived).containsExactly(true);
    }

    /** The answer to «Perdoar coima» says whether the scooter is back or still waits for a place. */
    @Test
    @Requirement("SCRUM-100")
    void theUseJustWaivedSaysItsLossFineWasWaived() {
        Payment refunded = new Payment(waiting, PaymentKind.LOSS, 30_000, PaymentStatus.PAID, NOW);
        refunded.refund();
        when(uses.findWithResidentById(7L)).thenReturn(Optional.of(waiting));
        when(payments.findByUseIdAndKind(7L, PaymentKind.LOSS)).thenReturn(Optional.of(refunded));

        assertThat(service.lost(7L).lossFineWaived()).isTrue();
        verify(payments).findByUseIdAndKind(7L, PaymentKind.LOSS);
    }

    @Test
    @Requirement("SCRUM-100")
    void anUnknownFranchiseOrResidenceIsNotFound() {
        assertThatThrownBy(() -> service.ofFranchise(99L)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.ofSubfleet(99L)).isInstanceOf(NotFoundException.class);
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
