package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.alocar.application.TariffService;

/** US14 (UC8): the franchisee sees and sets the rate per minute and the late fine of their city. */
@RestController
@RequestMapping("/api/v1/franchises/{franchiseId}/tariff")
public class TariffController {

    private final TariffService tariffService;

    public TariffController(TariffService tariffService) {
        this.tariffService = tariffService;
    }

    @GetMapping
    @PreAuthorize("@scope.readFranchise(authentication, #franchiseId)")
    public TariffResponse get(@PathVariable Long franchiseId) {
        return TariffResponse.from(franchiseId, tariffService.get(franchiseId));
    }

    /** Sets both rates, in euro cents; uses already started keep theirs. */
    @PutMapping
    @PreAuthorize("@scope.franchise(authentication, #franchiseId)")
    public TariffResponse define(@PathVariable Long franchiseId, @Valid @RequestBody DefineTariffRequest request) {
        return TariffResponse.from(
                franchiseId,
                tariffService.define(
                        franchiseId,
                        request.ratePerMinuteCents().longValueExact(),
                        request.finePerLateMinuteCents().longValueExact()));
    }
}
