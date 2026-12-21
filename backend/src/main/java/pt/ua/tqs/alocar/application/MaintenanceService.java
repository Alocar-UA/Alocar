package pt.ua.tqs.alocar.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.MaintenancePolicy;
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

    private static final Logger LOG = LoggerFactory.getLogger(MaintenanceService.class);
    private static final int MAX_DESCRIPTION = 500;

    private final MaintenanceTicketRepository tickets;
    private final ScooterRepository scooters;
    private final FranchiseRepository franchises;
    private final MaintenancePolicy policy;
    private final SubfleetRepository subfleets;
    private final Clock clock;

    public MaintenanceService(
            MaintenanceTicketRepository tickets,
            ScooterRepository scooters,
            FranchiseRepository franchises,
            MaintenancePolicy policy,
            SubfleetRepository subfleets,
            Clock clock) {
        this.tickets = tickets;
        this.scooters = scooters;
        this.franchises = franchises;
        this.policy = policy;
        this.subfleets = subfleets;
        this.clock = clock;
    }

    /**
     * SCRUM-362 (BR11): a fault the scooter detected itself (telemetry) opens a ticket, like a fault a
     * resident reports (US07). An available scooter goes to maintenance now; a scooter in use stays in
     * use and goes to maintenance when it is returned (UseService.returnScooter). Nothing is opened for
     * an unknown scooter, for a scooter that already has an open ticket, or for a fault detected no
     * later than the scooter's last repair (a delayed or repeated event). Returns the ticket opened.
     */
    public Optional<MaintenanceTicket> openDetectedFault(String scooterCode, String description, Instant detectedAt) {
        // Locked: a pick-up being paid ends first, and then the ticket opens on a scooter in use.
        Optional<Scooter> found = scooters.findByCodeForUpdate(scooterCode);
        if (found.isEmpty()) {
            LOG.debug("Fault of unknown scooter {} ignored", scooterCode);
            return Optional.empty();
        }
        Scooter scooter = found.get();
        if (hasOpenTicket(scooter.getId())) {
            LOG.info("Fault of {} ignored: it already has an open ticket", scooterCode);
            return Optional.empty();
        }
        if (tickets.existsByScooterIdAndClosedAtGreaterThanEqual(scooter.getId(), detectedAt)) {
            LOG.info("Fault of {} detected at {} ignored: repaired since", scooterCode, detectedAt);
            return Optional.empty();
        }
        if (scooter.isAvailable()) {
            scooter.reportFault();
            // Saved now, so a pick-up that changed the scooter meanwhile is caught before the ticket.
            scooters.saveAndFlush(scooter);
        }
        String text = description.length() > MAX_DESCRIPTION ? description.substring(0, MAX_DESCRIPTION) : description;
        return Optional.of(tickets.save(MaintenanceTicket.open(scooter, text, clock.instant(), policy)));
    }

    /** BR11: whether the scooter has a fault that was not repaired yet. */
    @Transactional(readOnly = true)
    public boolean hasOpenTicket(Long scooterId) {
        return tickets.existsByScooterIdAndClosedAtIsNull(scooterId);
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
     * <p>BR13 (fault reported during a use) is not built: the PO decided on 13/12/2026 to keep it only as
     * an idea (Product Specs §1.2, docs/po-decisions.md, answer 5). If it is ever built, the technician
     * says here whether the fault was real. Real: refund the use and waive its late fine (BR8). No fault
     * found: keep the use's charge and charge a fixed fine for the false report. Tickets with no use
     * behind them (reported at the hub or by telemetry) charge nothing.
     */
    public MaintenanceTicket close(Long ticketId) {
        MaintenanceTicket ticket = ticket(ticketId);
        if (!ticket.isOpen()) {
            throw new BusinessRuleException(TICKET_CLOSED, "O ticket já está fechado");
        }
        Scooter scooter = ticket.getScooter();
        if (scooter.getStatus() == ScooterStatus.RETIRED) {
            // Lost for good, so there is nothing to repair. Locked: if it comes back at this moment (US12)
            // it is refused here, and the scooter is not left in maintenance without a ticket.
            scooters.findByIdForUpdate(scooter.getId());
            ticket.close(clock.instant());
            return ticket;
        }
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
