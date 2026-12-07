package pt.ua.tqs.alocar.application;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.adapters.security.AuthenticatedAccount;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

@Service
@Transactional(readOnly = true)
public class HubService {

    private final HubRepository hubRepository;
    private final ScooterRepository scooterRepository;
    private final UseRepository useRepository;
    private final ResidentRepository residentRepository;
    private final Clock clock;

    public HubService(
            HubRepository hubRepository,
            ScooterRepository scooterRepository,
            UseRepository useRepository,
            ResidentRepository residentRepository,
            Clock clock) {
        this.hubRepository = hubRepository;
        this.scooterRepository = scooterRepository;
        this.useRepository = useRepository;
        this.residentRepository = residentRepository;
        this.clock = clock;
    }

    /**
     * BR12: the hubs in the caller's scope: all for the franchisor, the franchise's for a franchisee,
     * and the residence's for a manager or a resident.
     */
    public List<Hub> listHubs(AuthenticatedAccount who) {
        return switch (who.role()) {
            case FRANCHISOR -> hubRepository.findAllByOrderByNameAsc();
            case FRANCHISEE -> who.franchiseId() == null
                    ? List.of()
                    : hubRepository.findBySubfleetFranchiseIdOrderByNameAsc(who.franchiseId());
            case MANAGER -> hubsOfSubfleet(who.subfleetId());
            case RESIDENT -> hubsOfSubfleet(who.residentId() == null
                    ? null
                    : residentRepository.findById(who.residentId())
                            .map(Resident::getSubfleet)
                            .map(Subfleet::getId)
                            .orElse(null));
        };
    }

    private List<Hub> hubsOfSubfleet(Long subfleetId) {
        return subfleetId == null ? List.of() : hubRepository.findBySubfleetIdOrderByNameAsc(subfleetId);
    }

    /** US02: how many scooters are free at the hub right now. */
    public long countAvailableScooters(Long hubId) {
        return scooterRepository.countByHubIdAndStatus(hubId, ScooterStatus.AVAILABLE);
    }

    /**
     * US09 (UC6): the residence manager sets the hub's opening days and hours. Uses in progress are not
     * affected, but each one is warned if the hub now closes before its expected end.
     */
    @Transactional
    public Hub changeOpeningHours(Long hubId, Set<DayOfWeek> days, LocalTime openingTime, LocalTime closingTime) {
        // Locked, so two changes run one after the other and the warnings match the hours saved last.
        Hub hub = hubRepository
                .findByIdForUpdate(hubId)
                .orElseThrow(() -> new NotFoundException("Hub " + hubId + " not found"));
        hub.changeOpeningHours(days, openingTime, closingTime);
        for (Use use : useRepository.findByHubIdAndEndedAtIsNull(hubId)) {
            use.reviewHubHours(clock.instant(), clock.getZone());
        }
        return hub;
    }

    public List<Scooter> listScooters(Long hubId) {
        if (!hubRepository.existsById(hubId)) {
            throw new NotFoundException("Hub " + hubId + " not found");
        }
        return scooterRepository.findByHubIdOrderByCodeAsc(hubId);
    }
}
