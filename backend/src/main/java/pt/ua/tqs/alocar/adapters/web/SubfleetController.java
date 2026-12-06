package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.application.SubfleetService;

/** US10 (UC8): the franchisee creates the subfleet of each client residence and manages its join link. */
@RestController
public class SubfleetController {

    private final SubfleetService subfleetService;

    public SubfleetController(SubfleetService subfleetService) {
        this.subfleetService = subfleetService;
    }

    /**
     * Creates the subfleet of a client residence in the franchise; it starts with an active join
     * link, whose token is only returned here and when the link is replaced.
     */
    @PostMapping("/api/v1/franchises/{franchiseId}/subfleets")
    public ResponseEntity<CreatedSubfleetResponse> create(
            @PathVariable Long franchiseId, @Valid @RequestBody CreateSubfleetRequest request) {
        CreatedSubfleetResponse subfleet =
                CreatedSubfleetResponse.from(subfleetService.create(franchiseId, request.name()));
        return ResponseEntity.created(URI.create("/api/v1/subfleets/" + subfleet.id())).body(subfleet);
    }

    /** The subfleets of the franchise, by name. */
    @GetMapping("/api/v1/franchises/{franchiseId}/subfleets")
    public List<SubfleetResponse> list(@PathVariable Long franchiseId) {
        return subfleetService.list(franchiseId).stream().map(SubfleetResponse::from).toList();
    }

    @GetMapping("/api/v1/subfleets/{subfleetId}")
    public SubfleetResponse get(@PathVariable Long subfleetId) {
        return SubfleetResponse.from(subfleetService.get(subfleetId));
    }

    /** Replaces the join link with a new, active one; the previous link stops working. */
    @PostMapping("/api/v1/subfleets/{subfleetId}/join-link")
    public ResponseEntity<JoinLinkResponse> generateJoinLink(@PathVariable Long subfleetId) {
        JoinLinkResponse link = JoinLinkResponse.from(subfleetService.generateJoinLink(subfleetId));
        return ResponseEntity.created(URI.create("/api/v1/subfleets/" + subfleetId + "/join-link"))
                .body(link);
    }

    /** Refuses new accounts through the join link; residents who already joined keep their account. */
    @DeleteMapping("/api/v1/subfleets/{subfleetId}/join-link")
    public ResponseEntity<Void> disableJoinLink(@PathVariable Long subfleetId) {
        subfleetService.disableJoinLink(subfleetId);
        return ResponseEntity.noContent().build();
    }
}
