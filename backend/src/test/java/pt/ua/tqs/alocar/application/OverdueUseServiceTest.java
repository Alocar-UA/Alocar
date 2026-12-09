package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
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
import pt.ua.tqs.alocar.domain.PaymentKind;
import pt.ua.tqs.alocar.domain.PaymentStatus;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

/**
 * US12 (decided with Pedro): the franchisee's alert list shows a scooter not returned 48 h after the
 * expected end («Não devolvida», may be declared lost) and, for 7 days after it was declared lost, the
 * use whose loss fine may still be waived. The manager of the residence sees the same, read only.
 */
@ExtendWith(MockitoExtension.class)
class OverdueUseServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");
    private static final LateReturnPolicy POLICY =
            new LateReturnPolicy(5_000, Duration.ofHours(48), 30_000, Duration.ofDays(7));

    @Mock
    private UseRepository uses;

    @Mock
    private FranchiseRepository franchises;

    @Mock
    private SubfleetRepository subfleets;

    private Use notReturned;
    private Use lost;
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
        lenient().when(franchises.existsById(7L)).thenReturn(true);
        lenient().when(subfleets.existsById(1L)).thenReturn(true);
        service = new OverdueUseService(uses, franchises, subfleets, POLICY, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @Requirement("SCRUM-100")
    void theFranchiseSeesTheScootersNotReturnedFor48HoursAndTheLossFinesItMayStillWaive() {
        when(uses.findNotReturnedOfFranchise(7L, NOW.minus(Duration.ofHours(48)))).thenReturn(List.of(notReturned));
        when(uses.findLostOfFranchise(
                        7L, NOW.minus(Duration.ofDays(7)), PaymentKind.LOSS, List.of(PaymentStatus.PAID, PaymentStatus.DECLINED)))
                .thenReturn(List.of(lost));

        List<OverdueUse> overdue = service.ofFranchise(7L);

        assertThat(overdue).extracting(OverdueUse::use).containsExactly(notReturned, lost);
        assertThat(overdue.get(0).lateMinutes()).isEqualTo(52 * 60);
        assertThat(overdue.get(0).lossFineWaivableUntil()).isNull();
        assertThat(overdue.get(1).lateMinutes()).isEqualTo(49 * 60);
        assertThat(overdue.get(1).lossFineWaivableUntil()).isEqualTo(Instant.parse("2026-11-29T10:00:00Z"));
    }

    @Test
    @Requirement("SCRUM-100")
    void theManagerSeesThoseOfTheirResidence() {
        when(uses.findNotReturnedOfSubfleet(1L, NOW.minus(Duration.ofHours(48)))).thenReturn(List.of(notReturned));
        when(uses.findLostOfSubfleet(
                        1L, NOW.minus(Duration.ofDays(7)), PaymentKind.LOSS, List.of(PaymentStatus.PAID, PaymentStatus.DECLINED)))
                .thenReturn(List.of());

        assertThat(service.ofSubfleet(1L)).extracting(OverdueUse::use).containsExactly(notReturned);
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
