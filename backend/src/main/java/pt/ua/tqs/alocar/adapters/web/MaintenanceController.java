package pt.ua.tqs.alocar.adapters.web;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.application.MaintenanceService;

/**
 * UC9 / US13: the franchisee follows the maintenance tickets of the franchise and the technician
 * closes them after the repair. BR12: only the franchisee of the ticket's franchise closes it; the
 * franchisor reads the tickets of any franchise and the manager of a residence reads those of its
 * scooters. The resident who reported the fault does not read the ticket.
 */
@RestController
public class MaintenanceController {

    private final MaintenanceService maintenanceService;

    public MaintenanceController(MaintenanceService maintenanceService) {
        this.maintenanceService = maintenanceService;
    }

    /** The open tickets of the franchise, the nearest deadline first. 404 for an unknown franchise. */
    @GetMapping("/api/v1/franchises/{franchiseId}/maintenance-tickets")
    @PreAuthorize("@scope.readFranchise(authentication, #franchiseId)")
    public List<MaintenanceTicketResponse> openTickets(@PathVariable Long franchiseId) {
        return maintenanceService.openTickets(franchiseId).stream()
                .map(MaintenanceTicketResponse::from)
                .toList();
    }

    /**
     * The open tickets of one residence (subfleet), the nearest deadline first, for its manager (read
     * only) and the franchisee. 404 for an unknown residence.
     */
    @GetMapping("/api/v1/subfleets/{subfleetId}/maintenance-tickets")
    @PreAuthorize("@scope.readSubfleet(authentication, #subfleetId)")
    public List<MaintenanceTicketResponse> openTicketsOfSubfleet(@PathVariable Long subfleetId) {
        return maintenanceService.openTicketsOfSubfleet(subfleetId).stream()
                .map(MaintenanceTicketResponse::from)
                .toList();
    }

    /** One ticket, open or closed. */
    @GetMapping("/api/v1/maintenance-tickets/{ticketId}")
    @PreAuthorize("@scope.readTicket(authentication, #ticketId)")
    public MaintenanceTicketResponse ticket(@PathVariable Long ticketId) {
        return MaintenanceTicketResponse.from(maintenanceService.ticket(ticketId));
    }

    /**
     * The technician repaired the scooter: the ticket closes and the scooter is available again
     * (BR11). The ticket of a lost scooter closes too, and the scooter stays retired (scooterStatus). 409
     * TICKET_CLOSED if it was already closed, SCOOTER_NOT_IN_MAINTENANCE if the scooter is in use or may
     * have been stolen, SCOOTER_NOT_AVAILABLE if it changed meanwhile.
     */
    @PostMapping("/api/v1/maintenance-tickets/{ticketId}/close")
    @PreAuthorize("@scope.ticket(authentication, #ticketId)")
    public MaintenanceTicketResponse close(@PathVariable Long ticketId) {
        return MaintenanceTicketResponse.from(maintenanceService.close(ticketId));
    }
}
