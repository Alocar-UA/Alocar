package pt.ua.tqs.alocar.adapters.web;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.application.IndicatorsService;

/**
 * UC7. US15: the franchisee sees the use, revenue, fines and refused pick-ups of each subfleet; only the
 * franchisee of the franchise and the franchisor read them. US17: the franchisor compares the franchises
 * of the network. BR12: 403 for the other roles.
 */
@RestController
public class IndicatorsController {

    private final IndicatorsService indicatorsService;

    public IndicatorsController(IndicatorsService indicatorsService) {
        this.indicatorsService = indicatorsService;
    }

    /**
     * The indicators of each subfleet of the franchise, by name, for the days from {@code from} to
     * {@code to} (yyyy-MM-dd, both included, Lisbon time). Without {@code to} the period ends today;
     * without {@code from} it starts on the first day of that month. 400 if it ends before it starts.
     */
    @GetMapping("/api/v1/franchises/{franchiseId}/indicators")
    @PreAuthorize("@scope.readFranchise(authentication, #franchiseId)")
    public FranchiseIndicatorsResponse ofFranchise(
            @PathVariable Long franchiseId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return FranchiseIndicatorsResponse.from(indicatorsService.ofFranchise(franchiseId, from, to));
    }

    /**
     * US17: each franchise of the network, by city, with the indicators of its subfleets added up, for the
     * same period as {@link #ofFranchise}. Only the franchisor (BR12).
     */
    @GetMapping("/api/v1/network/indicators")
    @PreAuthorize("@scope.isFranchisor(authentication)")
    public NetworkIndicatorsResponse ofNetwork(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return NetworkIndicatorsResponse.from(indicatorsService.ofNetwork(from, to));
    }
}
