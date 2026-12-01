package pt.ua.tqs.alocar.application;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

@Service
@Transactional(readOnly = true)
public class HubService {

    private final HubRepository hubRepository;
    private final ScooterRepository scooterRepository;
    private final UseRepository useRepository;
    private final Clock clock;

    public HubService(
            HubRepository hubRepository,
            ScooterRepository scooterRepository,
            UseRepository useRepository,
            Clock clock) {
        this.hubRepository = hubRepository;
        this.scooterRepository = scooterRepository;
        this.useRepository = useRepository;
        this.clock = clock;
    }

    public List<Hub> listHubs() {
        return hubRepository.findAllByOrderByNameAsc();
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
