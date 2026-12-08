package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.application.FaultService;

/** UC5 / US07: a resident reports a fault on a scooter. */
@RestController
public class FaultController {

    private final FaultService faultService;

    public FaultController(FaultService faultService) {
        this.faultService = faultService;
    }

    /**
     * The scooter goes to maintenance and a maintenance ticket is opened. Refused with 409 when the
     * scooter is of another subfleet (BR2) or not available (SCOOTER_NOT_AVAILABLE).
     *
     * <p>US13 (SCRUM-101): the 201 carries the Location of the ticket, as the TODO of US07 asked.
     */
    @PostMapping("/api/v1/scooters/{scooterId}/faults")
    public ResponseEntity<FaultReportResponse> report(
            @PathVariable Long scooterId, @Valid @RequestBody ReportFaultRequest request) {
        FaultReportResponse ticket =
                FaultReportResponse.from(faultService.report(request.residentId(), scooterId, request.description()));
        return ResponseEntity.created(URI.create("/api/v1/maintenance-tickets/" + ticket.ticketId()))
                .body(ticket);
    }
}
