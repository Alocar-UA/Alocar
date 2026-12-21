package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.MaintenancePolicy;
import pt.ua.tqs.alocar.domain.MaintenanceTicket;
import pt.ua.tqs.alocar.domain.MaintenanceTicketRepository;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/**
 * SCRUM-362 / BR11: a fault the scooter detects itself (telemetry event FAULT_RAISED) opens a
 * maintenance ticket, like a fault a resident reports (US07), at most one open ticket per scooter.
 */
@ExtendWith(MockitoExtension.class)
class MaintenanceServiceDetectedFaultTest {

    private static final Instant DETECTED = Instant.parse("2026-11-23T08:35:00Z");
    private static final Instant NOW = Instant.parse("2026-11-23T08:35:01Z");
    private static final String DESCRIPTION = "Avaria detetada pela trotinete: BRAKE_WEAR (WARNING)";

    @Mock
    private MaintenanceTicketRepository tickets;

    @Mock
    private ScooterRepository scooters;

    @Mock
    private FranchiseRepository franchises;

    @Mock
    private SubfleetRepository subfleets;

    private MaintenanceService service;
    private Scooter scooter;

    @BeforeEach
    void setUp() {
        service = new MaintenanceService(
                tickets,
                scooters,
                franchises,
                new MaintenancePolicy(Duration.ofHours(48)),
                subfleets,
                Clock.fixed(NOW, ZoneId.of("Europe/Lisbon")));
        scooter = new Scooter("TR-004", new Hub("Hub Bloco B", "B", 8), ScooterStatus.AVAILABLE);
        ReflectionTestUtils.setField(scooter, "id", 4L);
        lenient().when(scooters.findByCodeForUpdate("TR-004")).thenReturn(Optional.of(scooter));
        lenient().when(tickets.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    @Requirement("SCRUM-101")
    void anAvailableScooterGoesToMaintenanceWithATicket() {
        Optional<MaintenanceTicket> opened = service.openDetectedFault("TR-004", DESCRIPTION, DETECTED);

        assertThat(opened).isPresent();
        assertThat(opened.get().getScooter()).isSameAs(scooter);
        assertThat(opened.get().getDescription()).isEqualTo(DESCRIPTION);
        assertThat(opened.get().getOpenedAt()).isEqualTo(NOW);
        assertThat(opened.get().getDeadline()).isEqualTo(NOW.plus(Duration.ofHours(48)));
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.MAINTENANCE);
        verify(scooters).saveAndFlush(scooter);
    }

    @Test
    @Requirement("SCRUM-101")
    void aScooterInUseGetsATicketAndStaysInUseUntilItIsReturned() {
        ReflectionTestUtils.setField(scooter, "status", ScooterStatus.IN_USE);

        assertThat(service.openDetectedFault("TR-004", DESCRIPTION, DETECTED)).isPresent();

        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.IN_USE);
    }

    @Test
    @Requirement("SCRUM-101")
    void aScooterAlreadyInMaintenanceWithoutTicketGetsOne() {
        ReflectionTestUtils.setField(scooter, "status", ScooterStatus.MAINTENANCE);

        assertThat(service.openDetectedFault("TR-004", DESCRIPTION, DETECTED)).isPresent();

        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.MAINTENANCE);
    }

    @Test
    @Requirement("SCRUM-101")
    void aScooterWithAnOpenTicketGetsNoSecondOne() {
        when(tickets.existsByScooterIdAndClosedAtIsNull(4L)).thenReturn(true);

        assertThat(service.openDetectedFault("TR-004", DESCRIPTION, DETECTED)).isEmpty();

        verify(tickets, never()).save(any());
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.AVAILABLE);
    }

    @Test
    @Requirement("SCRUM-101")
    void aFaultDetectedNoLaterThanTheLastRepairIsIgnored() {
        // A delayed or repeated event about a fault the technician has already repaired.
        when(tickets.existsByScooterIdAndClosedAtGreaterThanEqual(4L, DETECTED)).thenReturn(true);

        assertThat(service.openDetectedFault("TR-004", DESCRIPTION, DETECTED)).isEmpty();

        verify(tickets, never()).save(any());
    }

    @Test
    @Requirement("SCRUM-101")
    void aFaultOfAnUnknownScooterIsIgnored() {
        when(scooters.findByCodeForUpdate("LOAD-0001")).thenReturn(Optional.empty());

        assertThat(service.openDetectedFault("LOAD-0001", DESCRIPTION, DETECTED)).isEmpty();

        verify(tickets, never()).save(any());
    }

    @Test
    @Requirement("SCRUM-101")
    void aLongDescriptionIsCutToTheSizeOfATicket() {
        Optional<MaintenanceTicket> opened = service.openDetectedFault("TR-004", "x".repeat(600), DETECTED);

        assertThat(opened.orElseThrow().getDescription()).hasSize(500);
    }
}
