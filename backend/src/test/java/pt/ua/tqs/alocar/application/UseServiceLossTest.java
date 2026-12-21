package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.application.port.PaymentGateway;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.LateReturnPolicy;
import pt.ua.tqs.alocar.domain.MaintenanceTicketRepository;
import pt.ua.tqs.alocar.domain.Payment;
import pt.ua.tqs.alocar.domain.PaymentKind;
import pt.ua.tqs.alocar.domain.PaymentRepository;
import pt.ua.tqs.alocar.domain.PaymentStatus;
import pt.ua.tqs.alocar.domain.PickUpRefusalRepository;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.Tariff;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

/**
 * US12 (decided by the PO on 13/12/2026): a resident who does not return the scooter keeps paying the
 * late fine (BR8, now capped at 50 €). From 48 h late the franchisee may declare the scooter lost: the
 * use ends, the late fine until then and a 300 € loss fine are charged, and the scooter leaves the
 * fleet. Returned intact within 14 days, the franchisee may waive (refund) the loss fine.
 */
@ExtendWith(MockitoExtension.class)
class UseServiceLossTest {

    private static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");
    private static final Instant STARTED = Instant.parse("2026-11-23T08:35:00Z");
    private static final Instant EXPECTED_END = STARTED.plus(Duration.ofMinutes(240));
    private static final Instant LOST_AT = EXPECTED_END.plus(Duration.ofHours(48));
    private static final Tariff TARIFF = new Tariff(5, 20, Duration.ofMinutes(10), 10, 480);
    private static final LateReturnPolicy POLICY =
            new LateReturnPolicy(5_000, Duration.ofHours(48), 30_000, Duration.ofDays(14));

    @Mock
    private UseRepository uses;

    @Mock
    private ScooterRepository scooters;

    @Mock
    private HubRepository hubs;

    @Mock
    private ResidentRepository residents;

    @Mock
    private PaymentRepository payments;

    @Mock
    private PickUpRefusalRepository refusals;

    @Mock
    private MaintenanceTicketRepository tickets;

    @Mock
    private PaymentGateway gateway;

    private Hub hub;
    private Scooter scooter;
    private Use use;

    @BeforeEach
    void setUp() {
        Subfleet acacias = withId(new Subfleet(new Franchise("Vale da Ria"), "Residencial Quinta das Acácias"), 1L);
        hub = withId(new Hub("Hub Bloco A", "A", 8, acacias, null, null), 10L);
        Resident tiago = withId(new Resident("Tiago Mendes", "tiago.mendes@exemplo.pt", acacias), 100L);
        scooter = withId(new Scooter("TR-001", hub, ScooterStatus.AVAILABLE), 1000L);
        scooter.pickUp();
        use = withId(new Use(tiago, scooter, STARTED, 240, 1_200), 5L);
        lenient().when(uses.findByIdForUpdate(5L)).thenReturn(Optional.of(use));
        lenient().when(scooters.findByIdForUpdate(1000L)).thenReturn(Optional.of(scooter));
        lenient().when(gateway.charge(anyLong(), anyLong(), anyString())).thenReturn(true);
        lenient().when(gateway.refund(anyLong(), anyLong(), anyString())).thenReturn(true);
        lenient().when(hubs.findByIdForUpdate(10L)).thenReturn(Optional.of(hub));
        // The hub has 8 places; besides the lost scooter (retired, it takes none) 7 scooters are there.
        lenient().when(scooters.countByHubIdAndStatusNot(10L, ScooterStatus.RETIRED)).thenReturn(7L);
    }

    /** BR8 with its cap: 12 h late would be 144 € at 20 cents a minute; it stops at 50 €. */
    @Test
    @Requirement({"SCRUM-92", "SCRUM-100"})
    void aLateReturnPaysAtMostTheCap() {
        Use ended = serviceAt(EXPECTED_END.plus(Duration.ofHours(12))).returnScooter(5L, 10L);

        assertThat(ended.getFineCents()).isEqualTo(5_000);
        verify(gateway).charge(eq(100L), eq(5_000L), anyString());
    }

    @Test
    @Requirement("SCRUM-100")
    void from48HoursLateTheScooterIsDeclaredLostWithTheLateFineAndTheLossFine() {
        Use ended = serviceAt(LOST_AT).declareLost(5L);

        assertThat(ended.isActive()).isFalse();
        assertThat(ended.isLost()).isTrue();
        assertThat(ended.getEndedAt()).isEqualTo(LOST_AT);
        assertThat(ended.getFineCents()).isEqualTo(5_000);
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.RETIRED);
        List<Payment> charged = savedPayments(2);
        assertThat(charged).extracting(Payment::getKind).containsExactly(PaymentKind.FINE, PaymentKind.LOSS);
        assertThat(charged).extracting(Payment::getAmountCents).containsExactly(5_000L, 30_000L);
        assertThat(charged).extracting(Payment::getStatus).containsOnly(PaymentStatus.PAID);
        verify(gateway).charge(eq(100L), eq(30_000L), anyString());
    }

    /** A loss fine set to 0 € («proposta» changed by the group) charges nothing and records no payment. */
    @Test
    @Requirement("SCRUM-100")
    void withoutALossFineOnlyTheLateFineIsCharged() {
        LateReturnPolicy noLossFine = new LateReturnPolicy(5_000, Duration.ofHours(48), 0, Duration.ofDays(14));
        UseService service = new UseService(
                uses, scooters, hubs, residents, payments, refusals, tickets, gateway, TARIFF, noLossFine,
                Clock.fixed(LOST_AT, LISBON));

        service.declareLost(5L);

        assertThat(savedPayments(1)).extracting(Payment::getKind).containsExactly(PaymentKind.FINE);
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.RETIRED);
    }

    @Test
    @Requirement("SCRUM-100")
    void beforeThe48HoursItIsOnlyLate() {
        assertRefused(() -> serviceAt(LOST_AT.minusSeconds(1)).declareLost(5L), UseService.USE_NOT_LOST_YET);
        assertThat(use.isActive()).isTrue();
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.IN_USE);
        verify(gateway, never()).charge(anyLong(), anyLong(), anyString());
    }

    @Test
    @Requirement("SCRUM-100")
    void aReturnedScooterIsNotDeclaredLost() {
        serviceAt(EXPECTED_END).returnScooter(5L, 10L);

        assertRefused(() -> serviceAt(LOST_AT).declareLost(5L), "USE_ENDED");
    }

    @Test
    @Requirement("SCRUM-100")
    void aLostScooterReturnedIntactWithin14DaysGetsTheLossFineBack() {
        Payment loss = declaredLostWithLossPayment();

        Use waived = serviceAt(LOST_AT.plus(Duration.ofDays(14))).waiveLossFine(5L);

        assertThat(waived).isSameAs(use);
        assertThat(loss.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        verify(gateway).refund(eq(100L), eq(30_000L), anyString());
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.AVAILABLE);
    }

    @Test
    @Requirement("SCRUM-100")
    void after14DaysTheLossFineIsKept() {
        Payment loss = declaredLostWithLossPayment();

        assertRefused(
                () -> serviceAt(LOST_AT.plus(Duration.ofDays(14)).plusSeconds(1)).waiveLossFine(5L),
                UseService.LOSS_WAIVER_EXPIRED);
        assertThat(loss.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.RETIRED);
    }

    @Test
    @Requirement("SCRUM-100")
    void aLossFineIsWaivedOnce() {
        declaredLostWithLossPayment();
        serviceAt(LOST_AT.plusSeconds(60)).waiveLossFine(5L);

        assertRefused(() -> serviceAt(LOST_AT.plusSeconds(120)).waiveLossFine(5L), UseService.NO_LOSS_FINE);
        verify(gateway, times(1)).refund(anyLong(), anyLong(), anyString());
    }

    @Test
    @Requirement("SCRUM-100")
    void aUseThatWasNotLostHasNoLossFineToWaive() {
        serviceAt(EXPECTED_END).returnScooter(5L, 10L);

        assertRefused(() -> serviceAt(EXPECTED_END.plusSeconds(60)).waiveLossFine(5L), UseService.NO_LOSS_FINE);
    }

    @Test
    @Requirement("SCRUM-100")
    void aDeclinedRefundChangesNothing() {
        Payment loss = declaredLostWithLossPayment();
        when(gateway.refund(anyLong(), anyLong(), anyString())).thenReturn(false);

        assertRefused(() -> serviceAt(LOST_AT.plusSeconds(60)).waiveLossFine(5L), UseService.REFUND_DECLINED);
        assertThat(loss.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.RETIRED);
    }

    /** The resident could not pay the loss fine (it stays owed): when the scooter comes back, the debt goes. */
    @Test
    @Requirement("SCRUM-100")
    void aDeclinedLossFineIsWaivedWithoutARefund() {
        when(gateway.charge(anyLong(), eq(30_000L), anyString())).thenReturn(false);
        Payment loss = declaredLostWithLossPayment();
        assertThat(loss.getStatus()).isEqualTo(PaymentStatus.DECLINED);

        serviceAt(LOST_AT.plusSeconds(60)).waiveLossFine(5L);

        assertThat(loss.getStatus()).isEqualTo(PaymentStatus.WAIVED);
        verify(gateway, never()).refund(anyLong(), anyLong(), anyString());
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.AVAILABLE);
    }

    /**
     * SCRUM-1019: a replacement took the lost scooter's place, so its hub is full. The resident still gets
     * the loss fine back (the 14 days do not wait for a place); the scooter stays retired until there is one.
     */
    @Test
    @Requirement("SCRUM-100")
    void aLossFineIsWaivedEvenWhenTheHubIsFullAndTheScooterWaitsForAPlace() {
        Payment loss = declaredLostWithLossPayment();
        when(scooters.countByHubIdAndStatusNot(10L, ScooterStatus.RETIRED)).thenReturn(8L);

        serviceAt(LOST_AT.plusSeconds(60)).waiveLossFine(5L);

        assertThat(loss.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        verify(gateway).refund(eq(100L), eq(30_000L), anyString());
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.RETIRED);
    }

    /** BR11: a lost scooter that detected a fault before comes back to be repaired, not to be picked up. */
    @Test
    @Requirement("SCRUM-101")
    void br11ALostScooterThatComesBackWithAnOpenTicketGoesToMaintenance() {
        declaredLostWithLossPayment();
        when(tickets.existsByScooterIdAndClosedAtIsNull(1000L)).thenReturn(true);

        serviceAt(LOST_AT.plusSeconds(60)).waiveLossFine(5L);

        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.MAINTENANCE);
    }

    @Test
    @Requirement("SCRUM-101")
    void br11AScooterThatWaitedForAPlaceWithAnOpenTicketGoesToMaintenance() {
        declaredLostWithLossPayment();
        when(tickets.existsByScooterIdAndClosedAtIsNull(1000L)).thenReturn(true);
        when(scooters.countByHubIdAndStatusNot(10L, ScooterStatus.RETIRED)).thenReturn(8L);
        serviceAt(LOST_AT.plusSeconds(60)).waiveLossFine(5L);
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.RETIRED);

        when(scooters.countByHubIdAndStatusNot(10L, ScooterStatus.RETIRED)).thenReturn(7L);
        serviceAt(LOST_AT.plusSeconds(120)).returnLostScooter(5L);

        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.MAINTENANCE);
    }

    /** SCRUM-1019: the scooter that waited for a place goes back when its hub has one, not before. */
    @Test
    @Requirement("SCRUM-100")
    void aScooterWaitingForAPlaceGoesBackOnlyWhenItsHubHasOne() {
        declaredLostWithLossPayment();
        when(scooters.countByHubIdAndStatusNot(10L, ScooterStatus.RETIRED)).thenReturn(8L);
        serviceAt(LOST_AT.plusSeconds(60)).waiveLossFine(5L);

        assertRefused(() -> serviceAt(LOST_AT.plus(Duration.ofDays(9))).returnLostScooter(5L), FleetService.HUB_FULL);
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.RETIRED);

        when(scooters.countByHubIdAndStatusNot(10L, ScooterStatus.RETIRED)).thenReturn(7L);
        serviceAt(LOST_AT.plus(Duration.ofDays(9))).returnLostScooter(5L);
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.AVAILABLE);
    }

    @Test
    @Requirement("SCRUM-100")
    void onlyALostScooterWhoseLossFineWasWaivedIsPutBack() {
        assertRefused(() -> serviceAt(EXPECTED_END).returnLostScooter(5L), UseService.SCOOTER_NOT_WAITING);

        declaredLostWithLossPayment();
        assertRefused(() -> serviceAt(LOST_AT.plusSeconds(60)).returnLostScooter(5L), UseService.SCOOTER_NOT_WAITING);
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.RETIRED);
    }

    // --- helpers ---

    private Payment declaredLostWithLossPayment() {
        serviceAt(LOST_AT).declareLost(5L);
        Payment loss = savedPayments(2).get(1);
        lenient().when(payments.findByUseIdAndKind(5L, PaymentKind.LOSS)).thenReturn(Optional.of(loss));
        return loss;
    }

    private UseService serviceAt(Instant now) {
        return new UseService(
                uses, scooters, hubs, residents, payments, refusals, tickets, gateway, TARIFF, POLICY,
                Clock.fixed(now, LISBON));
    }

    private List<Payment> savedPayments(int count) {
        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(payments, times(count)).save(saved.capture());
        return saved.getAllValues();
    }

    private static void assertRefused(Runnable call, String rule) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(BusinessRuleException.class, e -> assertThat(e.getRule()).isEqualTo(rule));
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
