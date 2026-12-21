package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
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

/** US13 (UC9): the franchisee sees the open maintenance tickets and the technician closes them. */
@ExtendWith(MockitoExtension.class)
class MaintenanceServiceTest {

    private static final Instant OPENED = Instant.parse("2026-11-23T08:35:00Z");
    private static final Instant NOW = Instant.parse("2026-11-24T10:00:00Z");
    private static final long TICKET = 7L;
    private static final long VALE_DA_RIA = 1L;
    private static final long ACACIAS = 10L;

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
    private MaintenanceTicket ticket;

    @BeforeEach
    void setUp() {
        scooter = new Scooter("TR-003", new Hub("Hub Bloco A", "A", 8), ScooterStatus.MAINTENANCE);
        ticket = MaintenanceTicket.open(
                scooter, "Travão traseiro não trava", OPENED, new MaintenancePolicy(Duration.ofHours(48)));
        ReflectionTestUtils.setField(ticket, "id", TICKET);
        service = new MaintenanceService(
                tickets,
                scooters,
                franchises,
                new MaintenancePolicy(Duration.ofHours(48)),
                subfleets,
                Clock.fixed(NOW, ZoneId.of("Europe/Lisbon")));
        lenient().when(tickets.findWithScooterById(TICKET)).thenReturn(Optional.of(ticket));
    }

    @Test
    @Requirement("SCRUM-101")
    void closingTheTicketMakesTheRepairedScooterAvailable() {
        MaintenanceTicket closed = service.close(TICKET);

        assertThat(closed.isOpen()).isFalse();
        assertThat(closed.getClosedAt()).isEqualTo(NOW);
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.AVAILABLE);
        verify(scooters).saveAndFlush(scooter);
    }

    @Test
    @Requirement("SCRUM-101")
    void closedTicketIsNotClosedAgain() {
        service.close(TICKET);

        assertRefused(() -> service.close(TICKET), MaintenanceService.TICKET_CLOSED);
        assertThat(ticket.getClosedAt()).isEqualTo(NOW);
    }

    @Test
    @Requirement("SCRUM-101")
    void ticketOfAScooterStillInUseIsNotClosed() {
        ReflectionTestUtils.setField(scooter, "status", ScooterStatus.IN_USE);

        assertRefused(() -> service.close(TICKET), MaintenanceService.SCOOTER_NOT_IN_MAINTENANCE);

        assertThat(ticket.isOpen()).isTrue();
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.IN_USE);
        verify(scooters, never()).saveAndFlush(any());
    }

    /** The scooter was lost for good: nobody will repair it, so its ticket must not stay open forever. */
    @Test
    @Requirement("SCRUM-101")
    void ticketOfALostScooterIsClosedAndTheScooterStaysRetired() {
        ReflectionTestUtils.setField(scooter, "status", ScooterStatus.RETIRED);

        MaintenanceTicket closed = service.close(TICKET);

        assertThat(closed.getClosedAt()).isEqualTo(NOW);
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.RETIRED);
    }

    @Test
    @Requirement("SCRUM-101")
    void ticketOfAScooterThatMayHaveBeenStolenIsNotClosed() {
        ReflectionTestUtils.setField(scooter, "status", ScooterStatus.POSSIBLE_THEFT);

        assertRefused(() -> service.close(TICKET), MaintenanceService.SCOOTER_NOT_IN_MAINTENANCE);

        assertThat(ticket.isOpen()).isTrue();
    }

    @Test
    @Requirement("SCRUM-101")
    void concurrentCloseIsReportedAsAlreadyClosed() {
        when(scooters.saveAndFlush(scooter)).thenThrow(new ObjectOptimisticLockingFailureException(Scooter.class, 3L));

        assertRefused(() -> service.close(TICKET), MaintenanceService.TICKET_CLOSED);
    }

    @Test
    @Requirement("SCRUM-101")
    void unknownTicketIsNotFound() {
        assertThatThrownBy(() -> service.close(999L)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.ticket(999L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @Requirement("SCRUM-101")
    void ticketIsFoundById() {
        assertThat(service.ticket(TICKET)).isSameAs(ticket);
    }

    @Test
    @Requirement("SCRUM-101")
    void openTicketsOfAFranchiseComeFromTheRepository() {
        when(franchises.existsById(VALE_DA_RIA)).thenReturn(true);
        when(tickets.findOpenOfFranchise(VALE_DA_RIA)).thenReturn(List.of(ticket));

        assertThat(service.openTickets(VALE_DA_RIA)).containsExactly(ticket);
    }

    @Test
    @Requirement("SCRUM-101")
    void openTicketsOfAnUnknownFranchiseAreNotFound() {
        assertThatThrownBy(() -> service.openTickets(999L)).isInstanceOf(NotFoundException.class);
    }

    /** BR12: the manager of a residence follows (read only) the open tickets of its scooters. */
    @Test
    @Requirement("SCRUM-101")
    void openTicketsOfAResidenceComeFromTheRepository() {
        when(subfleets.existsById(ACACIAS)).thenReturn(true);
        when(tickets.findOpenOfSubfleet(ACACIAS)).thenReturn(List.of(ticket));

        assertThat(service.openTicketsOfSubfleet(ACACIAS)).containsExactly(ticket);
    }

    @Test
    @Requirement("SCRUM-101")
    void openTicketsOfAnUnknownResidenceAreNotFound() {
        assertThatThrownBy(() -> service.openTicketsOfSubfleet(999L)).isInstanceOf(NotFoundException.class);
    }

    private static void assertRefused(Runnable call, String rule) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(
                        BusinessRuleException.class, e -> assertThat(e.getRule()).isEqualTo(rule));
    }
}
