package pt.ua.tqs.alocar.application;

import java.time.Clock;
import java.util.Objects;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.application.port.MaintenanceTicket;
import pt.ua.tqs.alocar.application.port.MaintenanceTickets;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;

/** Use case UC5 / US07: a resident reports a fault on a scooter of their subfleet. */
@Service
@Transactional
public class FaultService {

    private final ResidentRepository residentRepository;
    private final ScooterRepository scooterRepository;
    private final MaintenanceTickets tickets;
    private final Clock clock;

    public FaultService(
            ResidentRepository residentRepository,
            ScooterRepository scooterRepository,
            MaintenanceTickets tickets,
            Clock clock) {
        this.residentRepository = residentRepository;
        this.scooterRepository = scooterRepository;
        this.tickets = tickets;
        this.clock = clock;
    }

    /**
     * The scooter goes to maintenance (BR11) and a maintenance ticket is opened. Only an available
     * scooter of the resident's subfleet (BR2) can be reported (Product Specs §3.3).
     */
    public MaintenanceTicket report(Long residentId, Long scooterId, String description) {
        Resident resident = residentRepository
                .findById(residentId)
                .orElseThrow(() -> new NotFoundException("Resident " + residentId + " not found"));
        Scooter scooter = scooterRepository
                .findById(scooterId)
                .orElseThrow(() -> new NotFoundException("Scooter " + scooterId + " not found"));
        if (!Objects.equals(scooter.getHub().getSubfleet().getId(), resident.getSubfleet().getId())) {
            throw new BusinessRuleException("BR2", "A trotinete não pertence à subfrota do residente");
        }
        if (!scooter.isAvailable()) {
            throw new BusinessRuleException(
                    FleetService.SCOOTER_NOT_AVAILABLE, "Só se reportam avarias de trotinetes disponíveis");
        }
        scooter.reportFault();
        try {
            // Saved now, so a pick-up that changed the scooter meanwhile is caught before the ticket.
            scooterRepository.saveAndFlush(scooter);
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new BusinessRuleException(
                    FleetService.SCOOTER_NOT_AVAILABLE, "A trotinete mudou de estado entretanto; tente de novo");
        }
        return tickets.open(scooter, description.strip(), clock.instant());
    }
}
