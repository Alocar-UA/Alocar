package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.MaintenancePolicy;
import pt.ua.tqs.alocar.domain.MaintenanceTicket;
import pt.ua.tqs.alocar.domain.MaintenanceTicketRepository;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Subfleet;

/** UC5 / US07: a resident reports a fault on an available scooter of their subfleet. */
@ExtendWith(MockitoExtension.class)
class FaultServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");
    private static final long TIAGO = 100L;
    private static final long TR_001 = 1000L;

    @Mock
    private ResidentRepository residentRepository;

    @Mock
    private ScooterRepository scooterRepository;

    // US13 (SCRUM-101): the ticket is now an entity in the database, saved through its repository.
    @Mock
    private MaintenanceTicketRepository tickets;

    private FaultService service;
    private Franchise valeDaRia;
    private Scooter scooter;

    @BeforeEach
    void setUp() {
        valeDaRia = new Franchise("Vale da Ria");
        Subfleet acacias = withId(new Subfleet(valeDaRia, "Residencial Quinta das Acácias"), 1L);
        Hub hubA = withId(new Hub("Hub Bloco A", "A", 8, acacias, null, null), 10L);
        Resident tiago = withId(new Resident("Tiago Mendes", "tiago.mendes@exemplo.pt", acacias), TIAGO);
        scooter = withId(new Scooter("TR-001", hubA, ScooterStatus.AVAILABLE), TR_001);
        service = new FaultService(
                residentRepository,
                scooterRepository,
                tickets,
                new MaintenancePolicy(Duration.ofHours(48)),
                Clock.fixed(NOW, ZoneId.of("Europe/Lisbon")));
        lenient().when(residentRepository.findById(TIAGO)).thenReturn(Optional.of(tiago));
        lenient().when(scooterRepository.findById(TR_001)).thenReturn(Optional.of(scooter));
    }

    @Test
    @Requirement("SCRUM-95")
    void reportPutsTheScooterInMaintenanceAndOpensATicket() {
        when(tickets.save(any(MaintenanceTicket.class))).thenAnswer(call -> call.getArgument(0));

        MaintenanceTicket ticket = service.report(TIAGO, TR_001, "  Travão traseiro não trava  ");

        assertThat(ticket.getScooter()).isSameAs(scooter);
        assertThat(ticket.getDescription()).isEqualTo("Travão traseiro não trava");
        assertThat(ticket.getOpenedAt()).isEqualTo(NOW);
        assertThat(ticket.isOpen()).isTrue();
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.MAINTENANCE);
        verify(scooterRepository).saveAndFlush(scooter);
        verify(tickets).save(ticket);
    }

    @Test
    @Requirement("SCRUM-101")
    void ticketOpenedByAReportHasTheDeadlineOfThePolicy() {
        when(tickets.save(any(MaintenanceTicket.class))).thenAnswer(call -> call.getArgument(0));

        MaintenanceTicket ticket = service.report(TIAGO, TR_001, "Pneu furado");

        assertThat(ticket.getDeadline()).isEqualTo(NOW.plus(Duration.ofHours(48)));
    }

    @Test
    @Requirement("SCRUM-95")
    void unknownResidentIsNotFound() {
        assertThatThrownBy(() -> service.report(999L, TR_001, "Pneu furado")).isInstanceOf(NotFoundException.class);

        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.AVAILABLE);
        verifyNoInteractions(tickets);
    }

    @Test
    @Requirement("SCRUM-95")
    void unknownScooterIsNotFound() {
        assertThatThrownBy(() -> service.report(TIAGO, 999L, "Pneu furado")).isInstanceOf(NotFoundException.class);

        verifyNoInteractions(tickets);
    }

    @Test
    @Requirement("SCRUM-95")
    void br2ScooterOfAnotherSubfleetIsRefused() {
        Subfleet salinas = withId(new Subfleet(valeDaRia, "Residência Salinas"), 2L);
        Hub otherHub = withId(new Hub("Hub Salinas", "S", 4, salinas, null, null), 20L);
        Scooter other = withId(new Scooter("TR-100", otherHub, ScooterStatus.AVAILABLE), 2000L);
        when(scooterRepository.findById(2000L)).thenReturn(Optional.of(other));

        assertRefused(() -> service.report(TIAGO, 2000L, "Pneu furado"), "BR2");

        assertThat(other.getStatus()).isEqualTo(ScooterStatus.AVAILABLE);
        verifyNoInteractions(tickets);
    }

    @Test
    @Requirement("SCRUM-95")
    void scooterInUseIsRefused() {
        ReflectionTestUtils.setField(scooter, "status", ScooterStatus.IN_USE);

        assertRefused(() -> service.report(TIAGO, TR_001, "Pneu furado"), FleetService.SCOOTER_NOT_AVAILABLE);

        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.IN_USE);
        verifyNoInteractions(tickets);
    }

    @Test
    @Requirement("SCRUM-95")
    void concurrentChangeIsReportedAsNotAvailable() {
        when(scooterRepository.saveAndFlush(any()))
                .thenThrow(new ObjectOptimisticLockingFailureException(Scooter.class, TR_001));

        assertRefused(() -> service.report(TIAGO, TR_001, "Pneu furado"), FleetService.SCOOTER_NOT_AVAILABLE);

        verifyNoInteractions(tickets);
    }

    private static void assertRefused(Runnable call, String rule) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(
                        BusinessRuleException.class, e -> assertThat(e.getRule()).isEqualTo(rule));
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
