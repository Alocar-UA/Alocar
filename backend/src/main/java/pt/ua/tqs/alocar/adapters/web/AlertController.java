package pt.ua.tqs.alocar.adapters.web;

import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.application.AlertService;
import pt.ua.tqs.alocar.domain.AlertStatus;
import pt.ua.tqs.alocar.domain.MaintenanceTicket;

/**
 * US12 (BR10, revised): the alerts raised by the telemetry and what the franchisee does with them. BR12:
 * the franchisee of the scooter's franchise acts; the manager of the residence and the franchisor only
 * read the lists. A closed alert answers 409 ALERT_CLOSED, an action on the other kind of alert 409
 * ALERT_WRONG_KIND.
 */
@RestController
public class AlertController {

    private final AlertService alerts;

    public AlertController(AlertService alerts) {
        this.alerts = alerts;
    }

    /** The alerts of the franchise in that status (default OPEN), the most recent first. */
    @GetMapping("/api/v1/franchises/{franchiseId}/alerts")
    @PreAuthorize("@scope.readFranchise(authentication, #franchiseId)")
    public List<AlertResponse> ofFranchise(
            @PathVariable Long franchiseId, @RequestParam(defaultValue = "OPEN") AlertStatus status) {
        return alerts.alertsOfFranchise(franchiseId, status).stream().map(AlertResponse::from).toList();
    }

    /** The alerts of one residence (subfleet) in that status (default OPEN), the most recent first. */
    @GetMapping("/api/v1/subfleets/{subfleetId}/alerts")
    @PreAuthorize("@scope.readSubfleet(authentication, #subfleetId)")
    public List<AlertResponse> ofSubfleet(
            @PathVariable Long subfleetId, @RequestParam(defaultValue = "OPEN") AlertStatus status) {
        return alerts.alertsOfSubfleet(subfleetId, status).stream().map(AlertResponse::from).toList();
    }

    /** THEFT: the scooter was found; it is available again, or in maintenance if it has an open ticket (BR11). */
    @PostMapping("/api/v1/alerts/{alertId}/recovery")
    @PreAuthorize("@scope.alert(authentication, #alertId)")
    public AlertResponse recovery(@PathVariable Long alertId) {
        return AlertResponse.from(alerts.markRecovered(alertId));
    }

    /** THEFT: the scooter was not found; it leaves the fleet (retired). */
    @PostMapping("/api/v1/alerts/{alertId}/loss")
    @PreAuthorize("@scope.alert(authentication, #alertId)")
    public AlertResponse loss(@PathVariable Long alertId) {
        return AlertResponse.from(alerts.markLost(alertId));
    }

    /** SPEEDING: seen, nothing more to do. */
    @PostMapping("/api/v1/alerts/{alertId}/dismissal")
    @PreAuthorize("@scope.alert(authentication, #alertId)")
    public AlertResponse dismissal(@PathVariable Long alertId) {
        return AlertResponse.from(alerts.dismiss(alertId));
    }

    /**
     * SPEEDING: the scooter goes to maintenance (US13), with a ticket. 409 SCOOTER_HAS_OPEN_TICKET,
     * SCOOTER_POSSIBLY_STOLEN, or SCOOTER_NOT_AVAILABLE if the scooter changed meanwhile.
     */
    @PostMapping("/api/v1/alerts/{alertId}/ticket")
    @PreAuthorize("@scope.alert(authentication, #alertId)")
    public ResponseEntity<MaintenanceTicketResponse> ticket(@PathVariable Long alertId) {
        MaintenanceTicket ticket = alerts.openTicket(alertId);
        return ResponseEntity.created(URI.create("/api/v1/maintenance-tickets/" + ticket.getId()))
                .body(MaintenanceTicketResponse.from(ticket));
    }
}
