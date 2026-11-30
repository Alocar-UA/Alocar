package pt.ua.tqs.alocar.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Tariff;

/**
 * Use case UC8 (manage the fleet), part of US14: the franchisee sets the rate per minute (BR4) and
 * the fine per late minute (BR8) of their city. BR12 (only their own franchise) needs authentication
 * and is left to the authentication story.
 */
@Service
@Transactional
public class TariffService {

    private final FranchiseRepository franchiseRepository;
    private final Tariff networkTariff;

    public TariffService(FranchiseRepository franchiseRepository, Tariff networkTariff) {
        this.franchiseRepository = franchiseRepository;
        this.networkTariff = networkTariff;
    }

    /** The tariff of the uses that start now in the franchise. */
    @Transactional(readOnly = true)
    public Tariff get(Long franchiseId) {
        return find(franchiseId).tariff(networkTariff);
    }

    /** Only new uses get the new rates; a use already started keeps its own. */
    public Tariff define(Long franchiseId, long ratePerMinuteCents, long finePerLateMinuteCents) {
        Franchise franchise = find(franchiseId);
        franchise.defineRates(ratePerMinuteCents, finePerLateMinuteCents);
        return franchise.tariff(networkTariff);
    }

    private Franchise find(Long franchiseId) {
        return franchiseRepository
                .findById(franchiseId)
                .orElseThrow(() -> new NotFoundException("Franchise " + franchiseId + " not found"));
    }
}
