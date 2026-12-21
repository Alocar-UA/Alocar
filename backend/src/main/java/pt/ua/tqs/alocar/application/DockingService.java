package pt.ua.tqs.alocar.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.AlertPolicy;
import pt.ua.tqs.alocar.domain.GeoPoint;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

/**
 * US04 (UC3, BR7): the resident returns the scooter by locking it at the hub where they picked it up. A
 * use ends when its scooter, after leaving, reports it is locked at that hub. The hub needs a location; at
 * a hub without one, or with a scooter without signal, the resident returns it in the app
 * ({@link UseService#returnScooter}).
 */
@Service
@Transactional
public class DockingService {

    private final UseRepository useRepository;
    private final UseService uses;
    private final AlertPolicy policy;
    private final Clock clock;

    public DockingService(UseRepository useRepository, UseService uses, AlertPolicy policy, Clock clock) {
        this.useRepository = useRepository;
        this.uses = uses;
        this.policy = policy;
        this.clock = clock;
    }

    /** A new reading of the scooter; {@code docked} when it says it is locked at some hub. */
    public void onReading(String scooterCode, Instant recordedAt, GeoPoint position, boolean docked) {
        Use use = useRepository.findActiveByScooterCodeForUpdate(scooterCode).orElse(null);
        if (use == null || !recordedAt.isAfter(use.getStartedAt())) {
            return;
        }
        Optional<GeoPoint> hub = use.getHub().location();
        if (hub.isEmpty()) {
            return;
        }
        // A scooter whose clock runs ahead must not add delay to the use.
        Instant now = clock.instant();
        Instant at = recordedAt.isAfter(now) ? now : recordedAt;
        boolean atPickUpHub = docked && !policy.isAwayFromHub(hub.get().distanceMetersTo(position));
        if (!atPickUpHub) {
            use.seenAwayFromHub(at);
        } else if (use.hasLeftHub()) {
            uses.endByLock(use, at);
        }
    }
}
