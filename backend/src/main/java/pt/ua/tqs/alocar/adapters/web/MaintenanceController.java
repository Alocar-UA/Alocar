package pt.ua.tqs.alocar.adapters.web;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.application.MaintenanceService;

/**
 * UC9 / US13: the franchisee follows the maintenance tickets of the franchise and the technician
 * closes them after the repair.
 *
 * <p>TODO(SCRUM-361, BR12): open to anyone until PR #42 is in main; then only the franchisee of the
 * ticket's franchise reads and closes, and the franchisor only reads.
 */
@RestController
public class MaintenanceController {

    private final MaintenanceService maintenanceService;

    public MaintenanceController(MaintenanceService maintenanceService) {
        this.maintenanceService = maintenanceService;
    }

    /** The open tickets of the franchise, the nearest deadline first. 404 for an unknown franchise. */
    @GetMapping("/api/v1/franchises/{franchiseId}/maintenance-tickets")
    public List<MaintenanceTicketResponse> openTickets(@PathVariable Long franchiseId) {
        return maintenanceService.openTickets(franchiseId).stream()
                .map(MaintenanceTicketResponse::from)
                .toList();
    }

    /** One ticket, open or closed. */
    @GetMapping("/api/v1/maintenance-tickets/{ticketId}")
    public MaintenanceTicketResponse ticket(@PathVariable Long ticketId) {
        return MaintenanceTicketResponse.from(maintenanceService.ticket(ticketId));
    }

    /**
     * The technician repaired the scooter: the ticket closes and the scooter is available again
     * (BR11). 409 TICKET_CLOSED if it was already closed, SCOOTER_NOT_IN_MAINTENANCE if the scooter
     * is not in maintenance (for instance, in use).
     */
    @PostMapping("/api/v1/maintenance-tickets/{ticketId}/close")
    public MaintenanceTicketResponse close(@PathVariable Long ticketId) {
        return MaintenanceTicketResponse.from(maintenanceService.close(ticketId));
    }
}
