package pt.ua.tqs.alocar.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.AlertPolicy;
import pt.ua.tqs.alocar.domain.GeoPoint;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

/**
 * US04 (UC3, BR7): the resident returns the scooter by locking it at the hub where they picked it up. A
 * use ends when its scooter, after leaving, reports it is locked at that hub.
 *
 * <p>The scooter names the hub by the id the fleet gives to it, which is learned from the scooters parked
 * there. Until it is known, the position tells (BR10's radius). At a hub without location, or with a
 * scooter without signal, the resident returns it in the app ({@link UseService#returnScooter}).
 */
@Service
@Transactional
public class DockingService {

    private final UseRepository useRepository;
    private final ScooterRepository scooterRepository;
    private final HubRepository hubRepository;
    private final UseService uses;
    private final AlertPolicy policy;
    private final Clock clock;

    public DockingService(
            UseRepository useRepository,
            ScooterRepository scooterRepository,
            HubRepository hubRepository,
            UseService uses,
            AlertPolicy policy,
            Clock clock) {
        this.useRepository = useRepository;
        this.scooterRepository = scooterRepository;
        this.hubRepository = hubRepository;
        this.uses = uses;
        this.policy = policy;
        this.clock = clock;
    }

    /**
     * A new reading of the scooter; {@code dockedAt} is the hub where it is locked, by the id the fleet gives
     * to it, or null if it is not locked at a hub.
     */
    public void onReading(String scooterCode, Instant recordedAt, GeoPoint position, String dockedAt) {
        Use use = useRepository.findActiveByScooterCodeForUpdate(scooterCode).orElse(null);
        if (use == null && dockedAt == null) {
            return;
        }
        Hub hub = use != null
                ? use.getHub()
                : scooterRepository.findByCode(scooterCode).map(Scooter::getHub).orElse(null);
        Optional<GeoPoint> location = hub == null ? Optional.empty() : hub.location();
        if (location.isEmpty()) {
            return;
        }
        boolean near = !policy.isAwayFromHub(location.get().distanceMetersTo(position));
        if (dockedAt != null && near && hub.getFleetHubId() == null && (use == null || !use.hasLeftHub())) {
            hubRepository.learnFleetHubId(hub.getId(), dockedAt);
        }
        if (use != null && recordedAt.isAfter(use.getStartedAt())) {
            followUse(use, recordedAt, near, dockedAt);
        }
    }

    private void followUse(Use use, Instant recordedAt, boolean near, String dockedAt) {
        Instant now = clock.instant();
        if (dockedAt == null) {
            // Unlocked beside the hub it has not left yet; once it left, only the lock brings it back.
            if (use.hasLeftHub() || !near) {
                use.seenAwayFromHub(now);
            }
            return;
        }
        String pickUpHub = use.getHub().getFleetHubId();
        if (pickUpHub == null ? near : pickUpHub.equals(dockedAt)) {
            if (use.hasLeftHub()) {
                // A scooter whose clock runs ahead must not add delay to the use (BR8).
                uses.endByLock(use, recordedAt.isAfter(now) ? now : recordedAt);
            }
        } else if (pickUpHub != null) {
            use.seenAwayFromHub(now);
        }
        // Locked far from a hub whose id is not known: it may be there with a wrong position. Not counted as
        // away, so after a minute the resident can return it in the app instead of paying a growing fine.
    }
}
