package pt.ua.tqs.alocar.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.Tariff;

/**
 * Use case UC8 (manage the fleet), part of US14: the franchisee sets the rate per minute (BR4) and
 * the fine per late minute (BR8) of their city. BR12 (only their own franchise) is checked by the
 * controller with {@code AccessScope}. US03: the resident reads the tariff of a hub of their subfleet
 * before picking up a scooter there.
 */
@Service
@Transactional
public class TariffService {

    private final FranchiseRepository franchiseRepository;
    private final HubRepository hubRepository;
    private final Tariff networkTariff;

    public TariffService(FranchiseRepository franchiseRepository, HubRepository hubRepository, Tariff networkTariff) {
        this.franchiseRepository = franchiseRepository;
        this.hubRepository = hubRepository;
        this.networkTariff = networkTariff;
    }

    /** The tariff of the uses that start now in the franchise. */
    @Transactional(readOnly = true)
    public Tariff get(Long franchiseId) {
        return find(franchiseId).tariff(networkTariff);
    }

    /** US03: the tariff of the uses that start now at the hub, the one of the hub's franchise. */
    @Transactional(readOnly = true)
    public Tariff forHub(Long hubId) {
        Subfleet subfleet = hubRepository
                .findById(hubId)
                .map(Hub::getSubfleet)
                .orElseThrow(() -> new NotFoundException("Hub " + hubId + " not found"));
        if (subfleet == null) {
            // A subfleet always belongs to a franchise; a hub outside any subfleet has no tariff.
            throw new NotFoundException("Hub " + hubId + " has no franchise");
        }
        return subfleet.getFranchise().tariff(networkTariff);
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
