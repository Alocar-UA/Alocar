package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.application.port.PaymentGateway;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.LateReturnPolicy;
import pt.ua.tqs.alocar.domain.Payment;
import pt.ua.tqs.alocar.domain.PaymentKind;
import pt.ua.tqs.alocar.domain.MaintenanceTicketRepository;
import pt.ua.tqs.alocar.domain.PaymentRepository;
import pt.ua.tqs.alocar.domain.PaymentStatus;
import pt.ua.tqs.alocar.domain.PickUpRefusal;
import pt.ua.tqs.alocar.domain.PickUpRefusalRepository;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.Tariff;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

@ExtendWith(MockitoExtension.class)
class UseServiceTest {

    private static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");
    private static final Tariff TARIFF = new Tariff(5, 20, Duration.ofMinutes(10), 10, 480);

    /** Late returns without a reachable cap, so these tests check BR8 as it was (the cap: UseServiceLossTest). */
    static final LateReturnPolicy NO_CAP =
            new LateReturnPolicy(Long.MAX_VALUE, Duration.ofHours(48), 30_000, Duration.ofDays(14));

    @Mock
    private UseRepository useRepository;

    @Mock
    private ScooterRepository scooterRepository;

    @Mock
    private HubRepository hubRepository;

    @Mock
    private ResidentRepository residentRepository;

    @Mock
    private PaymentGateway paymentGateway;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private PickUpRefusalRepository refusalRepository;

    @Mock
    private MaintenanceTicketRepository tickets;

    private final Logger useServiceLogger = (Logger) LoggerFactory.getLogger(UseService.class);
    private final ListAppender<ILoggingEvent> logAppender = new ListAppender<>();
    private final Franchise valeDaRia = new Franchise("Vale da Ria");
    private Subfleet acacias;
    private Hub hubA;
    private Resident tiago;
    private Scooter scooter;

    @BeforeEach
    void setUp() {
        acacias = withId(new Subfleet(valeDaRia, "Residencial Quinta das Acácias"), 1L);
        hubA = withId(new Hub("Hub Bloco A", "A", 8, acacias, LocalTime.of(7, 0), LocalTime.of(23, 0)), 10L);
        tiago = withId(new Resident("Tiago Mendes", "tiago.mendes@exemplo.pt", acacias), 100L);
        scooter = withId(new Scooter("TR-001", hubA, ScooterStatus.AVAILABLE), 1000L);
        lenient().when(residentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(tiago));
        lenient().when(scooterRepository.findByIdForUpdate(1000L)).thenReturn(Optional.of(scooter));
        lenient().when(paymentGateway.charge(anyLong(), anyLong(), anyString())).thenReturn(true);
        lenient().when(useRepository.save(any(Use.class))).thenAnswer(call -> call.getArgument(0));
        logAppender.start();
        useServiceLogger.addAppender(logAppender);
    }

    @AfterEach
    void detachLogAppender() {
        useServiceLogger.detachAppender(logAppender);
    }

    @Test
    @Requirement("SCRUM-91")
    void startLogsTheUseWithStructuredFields() {
        when(useRepository.save(any(Use.class))).thenAnswer(call -> withId(call.getArgument(0, Use.class), 5L));

        serviceAt(8, 35).start(100L, 1000L, 240);

        ILoggingEvent event = singleEvent("Use started");
        assertThat(keyValues(event))
                .containsOnly(
                        entry("useId", 5L),
                        entry("residentId", 100L),
                        entry("scooterId", 1000L),
                        entry("hubId", 10L));
    }

    @Test
    @Requirement("SCRUM-92")
    void returnLogsTheFineWithStructuredFields() {
        activeUseStartedAt(8, 35, 240);

        serviceAt(12, 49).returnScooter(5L, 10L);

        ILoggingEvent event = singleEvent("Scooter returned");
        assertThat(keyValues(event))
                .containsOnly(
                        entry("useId", 5L),
                        entry("residentId", 100L),
                        entry("hubId", 10L),
                        entry("fineCents", 14 * 20L));
    }

    private ILoggingEvent singleEvent(String message) {
        List<ILoggingEvent> events = logAppender.list.stream()
                .filter(event -> event.getFormattedMessage().equals(message))
                .toList();
        assertThat(events).hasSize(1);
        return events.get(0);
    }

    private static Map<String, Object> keyValues(ILoggingEvent event) {
        return event.getKeyValuePairs().stream().collect(Collectors.toMap(kv -> kv.key, kv -> kv.value));
    }

    private UseService serviceAt(int hour, int minute) {
        return serviceAt(hour, minute, TARIFF);
    }

    private UseService serviceAt(int hour, int minute, Tariff tariff) {
        Instant now = ZonedDateTime.of(2026, 11, 23, hour, minute, 0, 0, LISBON).toInstant();
        return new UseService(
                useRepository,
                scooterRepository,
                hubRepository,
                residentRepository,
                paymentRepository,
                refusalRepository,
                tickets,
                paymentGateway,
                tariff,
                NO_CAP,
                Clock.fixed(now, LISBON));
    }

    @Test
    @Requirement("SCRUM-91")
    void startChargesTheChosenDurationAndPicksUpTheScooter() {
        Use use = serviceAt(8, 35).start(100L, 1000L, 240);

        assertThat(use.getAmountPaidCents()).isEqualTo(1200);
        assertThat(use.getExpectedEndAt()).isEqualTo(Instant.parse("2026-11-23T12:35:00Z"));
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.IN_USE);
        verify(paymentGateway).charge(eq(100L), eq(1200L), anyString());
    }

    @Test
    @Requirement("SCRUM-91")
    void br2ScooterOfAnotherSubfleetIsRefused() {
        Subfleet salinas = withId(new Subfleet(valeDaRia, "Residência Salinas"), 2L);
        Hub otherHub = withId(new Hub("Hub Salinas", "S", 4, salinas, null, null), 20L);
        Scooter other = withId(new Scooter("TR-100", otherHub, ScooterStatus.AVAILABLE), 2000L);
        when(scooterRepository.findByIdForUpdate(2000L)).thenReturn(Optional.of(other));

        assertRefused(() -> serviceAt(10, 0).start(100L, 2000L, 60), "BR2");
    }

    @Test
    @Requirement("SCRUM-91")
    void br3ScooterNotAvailableIsRefused() {
        ReflectionTestUtils.setField(scooter, "status", ScooterStatus.MAINTENANCE);

        assertRefused(() -> serviceAt(10, 0).start(100L, 1000L, 60), "BR3");
    }

    @Test
    @Requirement("SCRUM-91")
    void br3StartBeforeOpeningIsRefusedAndAtOpeningIsAccepted() {
        assertRefused(() -> serviceAt(6, 59).start(100L, 1000L, 60), "BR3");
        assertThat(serviceAt(7, 0).start(100L, 1000L, 60).isActive()).isTrue();
    }

    @Test
    @Requirement("SCRUM-91")
    void br4DurationOutsideTheLimitsIsRefused() {
        assertRefused(() -> serviceAt(10, 0).start(100L, 1000L, 9), "BR4");
        assertRefused(() -> serviceAt(10, 0).start(100L, 1000L, 481), "BR4");
    }

    @Test
    @Requirement("SCRUM-91")
    void br5UseMustEndBeforeTheHubCloses() {
        assertRefused(() -> serviceAt(22, 0).start(100L, 1000L, 61), "BR5");
        assertThat(serviceAt(22, 0).start(100L, 1000L, 60).isActive()).isTrue();
    }

    @Test
    @Requirement("SCRUM-91")
    void br6SecondActiveUseIsRefused() {
        when(useRepository.existsByResidentIdAndEndedAtIsNull(100L)).thenReturn(true);

        assertRefused(() -> serviceAt(10, 0).start(100L, 1000L, 60), "BR6");
    }

    /** US15: the resident may be asking again for the scooter they already have: no lack of scooters. */
    @Test
    @Requirement("SCRUM-91")
    void br6IsCheckedBeforeTheScooterIsFoundUnavailable() {
        scooter.pickUp();
        when(useRepository.existsByResidentIdAndEndedAtIsNull(100L)).thenReturn(true);

        assertRefused(() -> serviceAt(10, 0).start(100L, 1000L, 60), "BR6");
        verify(refusalRepository, never()).save(any());
    }

    /** US15: a scooter that is no longer available counts as a pick-up refused for lack of scooters. */
    @Test
    @Requirement("SCRUM-103")
    void pickUpOfAScooterInUseIsRecordedAsARefusalAtItsHub() {
        scooter.pickUp();

        assertThatThrownBy(() -> serviceAt(10, 0).start(100L, 1000L, 60))
                .isInstanceOf(ScooterNotAvailableException.class)
                .extracting(e -> ((BusinessRuleException) e).getRule())
                .isEqualTo("BR3");
        PickUpRefusal refusal = savedRefusal();
        assertThat(refusal.getHub()).isSameAs(hubA);
        assertThat(refusal.getRefusedAt()).isEqualTo(Instant.parse("2026-11-23T10:00:00Z"));
        verify(paymentGateway, never()).charge(anyLong(), anyLong(), anyString());
    }

    @Test
    @Requirement("SCRUM-103")
    void pickUpOfAScooterInMaintenanceIsRecordedAsARefusal() {
        ReflectionTestUtils.setField(scooter, "status", ScooterStatus.MAINTENANCE);

        assertRefused(() -> serviceAt(10, 0).start(100L, 1000L, 60), "BR3");
        assertThat(savedRefusal().getHub()).isSameAs(hubA);
    }

    /** US15: a pick-up refused by another rule is not a lack of scooters, even if the scooter is in use. */
    @Test
    @Requirement("SCRUM-103")
    void pickUpsRefusedByOtherRulesAreNotRecordedAsRefusals() {
        Subfleet salinas = withId(new Subfleet(valeDaRia, "Residência Salinas"), 2L);
        Hub otherHub = withId(new Hub("Hub Salinas", "S", 4, salinas, null, null), 20L);
        Scooter otherInUse = withId(new Scooter("TR-100", otherHub, ScooterStatus.IN_USE), 2000L);
        when(scooterRepository.findByIdForUpdate(2000L)).thenReturn(Optional.of(otherInUse));

        assertRefused(() -> serviceAt(10, 0).start(100L, 2000L, 60), "BR2");
        assertRefused(() -> serviceAt(10, 0).start(100L, 1000L, 9), "BR4");
        assertRefused(() -> serviceAt(6, 59).start(100L, 1000L, 60), "BR3");
        assertRefused(() -> serviceAt(22, 0).start(100L, 1000L, 61), "BR5");
        when(useRepository.existsByResidentIdAndEndedAtIsNull(100L)).thenReturn(true);
        assertRefused(() -> serviceAt(10, 0).start(100L, 1000L, 60), "BR6");

        verify(refusalRepository, never()).save(any());
    }

    @Test
    @Requirement("SCRUM-103")
    void acceptedPickUpIsNotRecordedAsARefusal() {
        serviceAt(10, 0).start(100L, 1000L, 60);

        verify(refusalRepository, never()).save(any());
    }

    @Test
    @Requirement("SCRUM-91")
    void declinedPaymentDoesNotStartTheUse() {
        when(paymentGateway.charge(anyLong(), anyLong(), anyString())).thenReturn(false);

        assertThatThrownBy(() -> serviceAt(10, 0).start(100L, 1000L, 60))
                .isInstanceOf(PaymentDeclinedException.class);
        assertThat(scooter.isAvailable()).isTrue();
        verify(useRepository, never()).save(any());
    }

    @Test
    @Requirement("SCRUM-91")
    void unknownResidentOrScooterIsNotFound() {
        when(residentRepository.findByIdForUpdate(9L)).thenReturn(Optional.empty());
        when(scooterRepository.findByIdForUpdate(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> serviceAt(10, 0).start(9L, 1000L, 60)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> serviceAt(10, 0).start(100L, 9L, 60)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @Requirement("SCRUM-92")
    void br8ReturnLessThan10MinutesLateHasNoFine() {
        Use use = activeUseStartedAt(8, 35, 240);

        Use ended = serviceAt(12, 44).returnScooter(5L, 10L);

        assertThat(ended).isSameAs(use);
        assertThat(ended.getFineCents()).isZero();
        assertThat(scooter.isAvailable()).isTrue();
    }

    @Test
    @Requirement("SCRUM-92")
    void br8Return14MinutesLatePaysFineFor14Minutes() {
        activeUseStartedAt(8, 35, 240);

        Use ended = serviceAt(12, 49).returnScooter(5L, 10L);

        assertThat(ended.getFineCents()).isEqualTo(14 * 20);
        assertThat(ended.isActive()).isFalse();
    }

    @Test
    @Requirement("SCRUM-101")
    void aScooterWithAnOpenTicketGoesToMaintenanceWhenReturned() {
        // SCRUM-362: the scooter detected a fault during the use (telemetry), so its ticket is open.
        activeUseStartedAt(8, 35, 240);
        when(tickets.existsByScooterIdAndClosedAtIsNull(scooter.getId())).thenReturn(true);

        serviceAt(12, 0).returnScooter(5L, 10L);

        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.MAINTENANCE);
    }

    @Test
    @Requirement("SCRUM-92")
    void br7ReturnAtAnotherHubIsRefused() {
        activeUseStartedAt(8, 35, 240);

        assertRefused(() -> serviceAt(12, 0).returnScooter(5L, 99L), "BR7");
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.IN_USE);
    }

    /** The API is only for a scooter that never left; from the unlock on, only the lock ends the use. */
    @Test
    @Requirement("SCRUM-92")
    void br7TheApiDoesNotReturnAScooterThatLeftItsHub() {
        Use use = activeUseStartedAt(8, 35, 240);
        use.readingReceived(false, null, at(9, 0));

        assertRefused(() -> serviceAt(12, 1).returnScooter(5L, 10L), "BR7");
        assertThat(use.isActive()).isTrue();
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.IN_USE);
    }

    /** BR8: nobody knows where the scooter was after 12:49, so the delay counts until then. */
    @Test
    @Requirement("SCRUM-92")
    void br8LosingTheSignalEndsTheUseAndChargesTheFineUntilTheLastReading() {
        Use use = activeUseStartedAt(8, 35, 240);
        use.readingReceived(false, null, at(12, 49));
        when(tickets.existsByScooterIdAndClosedAtIsNull(scooter.getId())).thenReturn(true);

        serviceAt(12, 54).endBySignalLoss(use);

        assertThat(use.isSignalLost()).isTrue();
        assertThat(use.getEndedAt()).isEqualTo(at(12, 49));
        assertThat(use.getFineCents()).isEqualTo(14 * 20);
        assertThat(savedPayment().getAmountCents()).isEqualTo(14 * 20);
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.MAINTENANCE);
    }

    /** BR8: the delay counts until the scooter was locked (12:49), not until the message was handled. */
    @Test
    @Requirement("SCRUM-92")
    void br8LockingTheScooterEndsTheUseAndChargesTheFineUntilThen() {
        Use use = activeUseStartedAt(8, 35, 240);

        serviceAt(13, 0).endByLock(use, at(12, 49));

        assertThat(use.getEndedAt()).isEqualTo(at(12, 49));
        assertThat(use.getFineCents()).isEqualTo(14 * 20);
        assertThat(savedPayment().getAmountCents()).isEqualTo(14 * 20);
        assertThat(scooter.isAvailable()).isTrue();
    }

    @Test
    @Requirement("SCRUM-101")
    void br11AScooterLockedWithAnOpenTicketGoesToMaintenance() {
        Use use = activeUseStartedAt(8, 35, 240);
        when(tickets.existsByScooterIdAndClosedAtIsNull(scooter.getId())).thenReturn(true);

        serviceAt(12, 0).endByLock(use, at(12, 0));

        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.MAINTENANCE);
    }

    @Test
    @Requirement("SCRUM-92")
    void endedUseCannotBeReturnedAgain() {
        activeUseStartedAt(8, 35, 60);
        serviceAt(9, 30).returnScooter(5L, 10L);

        assertRefused(() -> serviceAt(9, 31).returnScooter(5L, 10L), "USE_ENDED");
    }

    @Test
    @Requirement("SCRUM-94")
    void historyOfUnknownResidentIsNotFound() {
        when(residentRepository.existsById(9L)).thenReturn(false);

        assertThatThrownBy(() -> serviceAt(10, 0).history(9L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @Requirement("SCRUM-94")
    void historyListsTheResidentsUses() {
        Use use = activeUseStartedAt(8, 35, 60);
        when(residentRepository.existsById(100L)).thenReturn(true);
        when(useRepository.findByResidentIdOrderByStartedAtDesc(100L)).thenReturn(List.of(use));

        assertThat(serviceAt(10, 0).history(100L)).containsExactly(use);
    }

    /** US06: the duration charged at pick-up shows in the resident's payments. */
    @Test
    @Requirement({"SCRUM-91", "SCRUM-94"})
    void startRecordsThePaymentOfTheChosenDuration() {
        Use use = serviceAt(8, 35).start(100L, 1000L, 240);

        Payment payment = savedPayment();
        assertThat(payment.getUse()).isSameAs(use);
        assertThat(payment.getKind()).isEqualTo(PaymentKind.USE);
        assertThat(payment.getAmountCents()).isEqualTo(1200);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PAID);
    }

    /** US06 + BR8: a late return charges the fine and records it as a payment. */
    @Test
    @Requirement({"SCRUM-92", "SCRUM-94"})
    void br8LateReturnChargesTheFineAndRecordsIt() {
        Use use = activeUseStartedAt(8, 35, 240);

        serviceAt(12, 49).returnScooter(5L, 10L);

        verify(paymentGateway).charge(eq(100L), eq(280L), anyString());
        Payment fine = savedPayment();
        assertThat(fine.getUse()).isSameAs(use);
        assertThat(fine.getKind()).isEqualTo(PaymentKind.FINE);
        assertThat(fine.getAmountCents()).isEqualTo(280);
        assertThat(fine.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(fine.getCreatedAt()).isEqualTo(use.getEndedAt());
    }

    /** BR8 boundary: exactly 10 min 00 s late already charges the fine for 10 minutes. */
    @Test
    @Requirement({"SCRUM-92", "SCRUM-94"})
    void br8Return10MinutesLateChargesTheFine() {
        activeUseStartedAt(8, 35, 240);

        serviceAt(12, 45).returnScooter(5L, 10L);

        verify(paymentGateway).charge(eq(100L), eq(200L), anyString());
        assertThat(savedPayment().getAmountCents()).isEqualTo(200);
    }

    /** A payment service outage must not keep the use open (the fine would keep growing). */
    @Test
    @Requirement({"SCRUM-92", "SCRUM-94"})
    void paymentServiceOutageEndsTheUseAndRecordsTheFineAsOwed() {
        Use use = activeUseStartedAt(8, 35, 240);
        when(paymentGateway.charge(anyLong(), anyLong(), anyString()))
                .thenThrow(new IllegalStateException("payment service unavailable"));

        serviceAt(12, 49).returnScooter(5L, 10L);

        assertThat(use.isActive()).isFalse();
        assertThat(scooter.isAvailable()).isTrue();
        assertThat(savedPayment().getStatus()).isEqualTo(PaymentStatus.DECLINED);
    }

    /** Two returns of the same use at once: the use is read with a lock, so only one ends it and pays. */
    @Test
    @Requirement("SCRUM-92")
    void returnReadsTheUseWithALock() {
        activeUseStartedAt(8, 35, 240);

        serviceAt(12, 49).returnScooter(5L, 10L);

        verify(useRepository).findByIdForUpdate(5L);
        verify(useRepository, never()).findById(5L);
    }

    /** With a tariff of 0 €/min nothing is charged, so there is no payment to record. */
    @Test
    @Requirement("SCRUM-94")
    void freeUseRecordsNoPayment() {
        Tariff free = new Tariff(0, 20, Duration.ofMinutes(10), 10, 480);

        assertThat(serviceAt(8, 35, free).start(100L, 1000L, 60).isActive()).isTrue();

        verify(paymentRepository, never()).save(any());
    }

    @Test
    @Requirement({"SCRUM-92", "SCRUM-94"})
    void br8ReturnLessThan10MinutesLateChargesNothing() {
        activeUseStartedAt(8, 35, 240);

        serviceAt(12, 44).returnScooter(5L, 10L);

        verify(paymentGateway, never()).charge(anyLong(), anyLong(), anyString());
        verify(paymentRepository, never()).save(any());
    }

    /** A declined fine does not keep the scooter: the use ends and the fine stays owed. */
    @Test
    @Requirement({"SCRUM-92", "SCRUM-94"})
    void declinedFineEndsTheUseAndIsRecordedAsDeclined() {
        Use use = activeUseStartedAt(8, 35, 240);
        when(paymentGateway.charge(anyLong(), anyLong(), anyString())).thenReturn(false);

        serviceAt(12, 49).returnScooter(5L, 10L);

        assertThat(use.isActive()).isFalse();
        assertThat(scooter.isAvailable()).isTrue();
        assertThat(savedPayment().getStatus()).isEqualTo(PaymentStatus.DECLINED);
    }

    @Test
    @Requirement("SCRUM-94")
    void paymentsOfUnknownResidentAreNotFound() {
        when(residentRepository.existsById(9L)).thenReturn(false);

        assertThatThrownBy(() -> serviceAt(10, 0).payments(9L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @Requirement("SCRUM-94")
    void paymentsListsTheResidentsPayments() {
        Use use = activeUseStartedAt(8, 35, 60);
        Payment payment = new Payment(use, PaymentKind.USE, 300, PaymentStatus.PAID, use.getStartedAt());
        when(residentRepository.existsById(100L)).thenReturn(true);
        when(paymentRepository.findByResidentIdOrderByCreatedAtDescIdDesc(100L)).thenReturn(List.of(payment));

        assertThat(serviceAt(10, 0).payments(100L)).containsExactly(payment);
    }

    private PickUpRefusal savedRefusal() {
        ArgumentCaptor<PickUpRefusal> refusal = ArgumentCaptor.forClass(PickUpRefusal.class);
        verify(refusalRepository).save(refusal.capture());
        return refusal.getValue();
    }

    private Payment savedPayment() {
        ArgumentCaptor<Payment> payment = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(payment.capture());
        return payment.getValue();
    }

    private static Instant at(int hour, int minute) {
        return ZonedDateTime.of(2026, 11, 23, hour, minute, 0, 0, LISBON).toInstant();
    }

    private Use activeUseStartedAt(int hour, int minute, int durationMinutes) {
        scooter.pickUp();
        Instant start = ZonedDateTime.of(2026, 11, 23, hour, minute, 0, 0, LISBON).toInstant();
        Use use = withId(new Use(tiago, scooter, start, durationMinutes, durationMinutes * 5L), 5L);
        lenient().when(useRepository.findById(5L)).thenReturn(Optional.of(use));
        lenient().when(useRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(use));
        return use;
    }

    private static void assertRefused(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String rule) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).getRule())
                .isEqualTo(rule);
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
