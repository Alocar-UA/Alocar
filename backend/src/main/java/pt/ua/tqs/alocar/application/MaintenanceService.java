package pt.ua.tqs.alocar.application;

import java.time.Clock;
import java.util.List;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.MaintenanceTicket;
import pt.ua.tqs.alocar.domain.MaintenanceTicketRepository;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/**
 * Use case UC9 / US13: the franchisee follows the open maintenance tickets of the franchise and the
 * technician closes each one after repairing its scooter, which becomes available again (BR11). The
 * manager of a residence follows the tickets of its scooters. Who may read or close is decided in
 * {@code MaintenanceController} (BR12).
 */
@Service
@Transactional
public class MaintenanceService {

    public static final String TICKET_CLOSED = "TICKET_CLOSED";
    public static final String SCOOTER_NOT_IN_MAINTENANCE = "SCOOTER_NOT_IN_MAINTENANCE";

    private final MaintenanceTicketRepository tickets;
    private final ScooterRepository scooters;
    private final FranchiseRepository franchises;
    private final SubfleetRepository subfleets;
    private final Clock clock;

    public MaintenanceService(
            MaintenanceTicketRepository tickets,
            ScooterRepository scooters,
            FranchiseRepository franchises,
            SubfleetRepository subfleets,
            Clock clock) {
        this.tickets = tickets;
        this.scooters = scooters;
        this.franchises = franchises;
        this.subfleets = subfleets;
        this.clock = clock;
    }

    /** The open tickets of a franchise, the nearest deadline first. */
    @Transactional(readOnly = true)
    public List<MaintenanceTicket> openTickets(Long franchiseId) {
        if (!franchises.existsById(franchiseId)) {
            throw new NotFoundException("Franchise " + franchiseId + " not found");
        }
        return tickets.findOpenOfFranchise(franchiseId);
    }

    /** The open tickets of a residence (subfleet), the nearest deadline first. */
    @Transactional(readOnly = true)
    public List<MaintenanceTicket> openTicketsOfSubfleet(Long subfleetId) {
        if (!subfleets.existsById(subfleetId)) {
            throw new NotFoundException("Subfleet " + subfleetId + " not found");
        }
        return tickets.findOpenOfSubfleet(subfleetId);
    }

    @Transactional(readOnly = true)
    public MaintenanceTicket ticket(Long ticketId) {
        return tickets.findWithScooterById(ticketId)
                .orElseThrow(() -> new NotFoundException("Maintenance ticket " + ticketId + " not found"));
    }

    /**
     * UC9: the technician repaired the scooter, so the ticket is closed and the scooter is available
     * again. A closed ticket is not closed again, and a scooter still in use is not repaired.
     *
     * <p>TODO(US13, SCRUM-101): if the PO accepts BR13 «proposta» (fault reported during a use), the
     * technician says here whether the fault was real. Real: refund the use and waive its late fine
     * (BR8). No fault found: keep the use's charge and charge a fixed fine for the false report
     * (alocar.maintenance.false-report-fine-cents, «proposta»). Tickets with no use behind them
     * (reported at the hub or by telemetry) charge nothing.
     */
    public MaintenanceTicket close(Long ticketId) {
        MaintenanceTicket ticket = ticket(ticketId);
        if (!ticket.isOpen()) {
            throw new BusinessRuleException(TICKET_CLOSED, "O ticket já está fechado");
        }
        Scooter scooter = ticket.getScooter();
        if (scooter.getStatus() != ScooterStatus.MAINTENANCE) {
            throw new BusinessRuleException(
                    SCOOTER_NOT_IN_MAINTENANCE, "A trotinete não está em manutenção; o ticket não pode ser fechado");
        }
        scooter.repair();
        ticket.close(clock.instant());
        try {
            // The scooter's version catches a second close of the same ticket at the same moment.
            scooters.saveAndFlush(scooter);
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new BusinessRuleException(TICKET_CLOSED, "O ticket já está fechado");
        }
        return ticket;
    }
}
