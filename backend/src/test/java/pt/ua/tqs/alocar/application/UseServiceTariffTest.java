package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.application.port.PaymentGateway;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.MaintenanceTicketRepository;
import pt.ua.tqs.alocar.domain.PaymentRepository;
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

/** US14: each use is priced (BR4) and fined (BR8) with the rates its franchise had when it started. */
@ExtendWith(MockitoExtension.class)
class UseServiceTariffTest {

    private static final Tariff NETWORK = new Tariff(5, 20, Duration.ofMinutes(10), 10, 480);
    private static final Instant START = Instant.parse("2026-11-23T08:35:00Z");
    private static final Instant EXPECTED_END = START.plus(Duration.ofMinutes(60));

    @Mock
    private UseRepository useRepository;

    @Mock
    private ScooterRepository scooterRepository;

    @Mock
    private HubRepository hubRepository;

    @Mock
    private ResidentRepository residentRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private PaymentGateway paymentGateway;

    @Mock
    private PickUpRefusalRepository refusalRepository;

    @Mock
    private MaintenanceTicketRepository tickets;

    private final Franchise valeDaRia = new Franchise("Vale da Ria");
    private Resident tiago;
    private Scooter scooter;

    @BeforeEach
    void setUp() {
        Subfleet acacias = withId(new Subfleet(valeDaRia, "Residencial Quinta das Acácias"), 1L);
        Hub hub = withId(new Hub("Hub Bloco A", "A", 8, acacias, null, null), 10L);
        tiago = withId(new Resident("Tiago Mendes", "tiago.mendes@exemplo.pt", acacias), 100L);
        scooter = withId(new Scooter("TR-001", hub, ScooterStatus.AVAILABLE), 1000L);
        lenient().when(residentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(tiago));
        lenient().when(scooterRepository.findByIdForUpdate(1000L)).thenReturn(Optional.of(scooter));
        lenient().when(paymentGateway.charge(anyLong(), anyLong(), anyString())).thenReturn(true);
        lenient().when(useRepository.save(any(Use.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @Requirement("SCRUM-102")
    void br4NewUsePaysTheRateOfItsFranchise() {
        valeDaRia.defineRates(7, 35);

        assertThat(startUse().getAmountPaidCents()).isEqualTo(60 * 7);
        verify(paymentGateway).charge(eq(100L), eq(420L), anyString());
    }

    @Test
    @Requirement("SCRUM-102")
    void br8NewUseIsFinedWithTheRateOfItsFranchise() {
        valeDaRia.defineRates(7, 35);
        Use use = startUse();

        assertThat(returnLate(use, Duration.ofMinutes(10)).getFineCents()).isEqualTo(10 * 35);
    }

    /** BR8 boundary: the franchise sets the amount, not the 10 minutes. */
    @Test
    @Requirement("SCRUM-102")
    void br8Return9Min59sLateHasNoFineWithTheFranchiseRate() {
        valeDaRia.defineRates(7, 35);
        Use use = startUse();

        assertThat(returnLate(use, Duration.ofMinutes(10).minusSeconds(1)).getFineCents())
                .isZero();
    }

    /** The resident agreed to the fine in force at pick-up; a later change only reaches new uses. */
    @Test
    @Requirement("SCRUM-102")
    void br8UseAlreadyStartedKeepsTheFineItStartedWith() {
        valeDaRia.defineRates(7, 35);
        Use use = startUse();
        valeDaRia.defineRates(9, 90);

        assertThat(returnLate(use, Duration.ofMinutes(10)).getFineCents()).isEqualTo(10 * 35);
    }

    /** The same holds when the franchise had no rates of its own at pick-up. */
    @Test
    @Requirement("SCRUM-102")
    void br8UseStartedWithTheNetworkTariffKeepsItsFine() {
        Use use = startUse();
        valeDaRia.defineRates(9, 90);

        assertThat(returnLate(use, Duration.ofMinutes(10)).getFineCents()).isEqualTo(10 * 20);
    }

    /** Uses from before US14 have no fine rate stored: they started with the network tariff. */
    @Test
    @Requirement("SCRUM-102")
    void br8UseFromBeforeFranchiseRatesIsFinedWithTheNetworkTariff() {
        valeDaRia.defineRates(9, 90);
        scooter.pickUp();
        Use use = new Use(tiago, scooter, START, 60, 300);

        assertThat(returnLate(use, Duration.ofMinutes(10)).getFineCents()).isEqualTo(10 * 20);
    }

    private Use startUse() {
        return serviceAt(START).start(100L, 1000L, 60);
    }

    private Use returnLate(Use use, Duration delay) {
        lenient().when(useRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(use));
        return serviceAt(EXPECTED_END.plus(delay)).returnScooter(5L, 10L);
    }

    private UseService serviceAt(Instant now) {
        return new UseService(
                useRepository,
                scooterRepository,
                hubRepository,
                residentRepository,
                paymentRepository,
                refusalRepository,
                tickets,
                paymentGateway,
                NETWORK,
                UseServiceTest.NO_CAP,
                Clock.fixed(now, ZoneOffset.UTC));
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
