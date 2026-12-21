package pt.ua.tqs.alocar.application;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

/**
 * US04 (UC3, BR7): the scooter ends its own use. Unlocking it tells that it left; locking it again at the hub
 * where it was picked up returns it. The scooter says at which hub it is locked, so no position is needed.
 *
 * <p>If it stops sending its signal, nobody can know when it is back, so the use ends after a while («proposta»,
 * alocar.uses.signal-lost-after; {@link LostSignalJob}) and the franchisee gets a ticket for the scooter.
 */
@Service
@Transactional
public class DockingService {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final UseRepository useRepository;
    private final ScooterRepository scooterRepository;
    private final UseService uses;
    private final MaintenanceService maintenance;
    private final FleetSignal fleet;
    private final Clock clock;

    public DockingService(
            UseRepository useRepository,
            ScooterRepository scooterRepository,
            UseService uses,
            MaintenanceService maintenance,
            FleetSignal fleet,
            Clock clock) {
        this.useRepository = useRepository;
        this.scooterRepository = scooterRepository;
        this.uses = uses;
        this.maintenance = maintenance;
        this.fleet = fleet;
        this.clock = clock;
    }

    /**
     * A new reading of the scooter: whether it is locked, and at which hub it is, by the id the fleet gives to
     * it, or null if the scooter does not say.
     */
    public void onReading(String scooterCode, Instant recordedAt, boolean locked, String hubId) {
        fleet.heard();
        // The use is locked before the scooter, in the same order as every other return.
        useRepository.findActiveByScooterCodeForUpdate(scooterCode)
                .filter(use -> recordedAt.isAfter(use.getStartedAt()))
                .ifPresent(use -> followUse(use, recordedAt, locked, hubId));
        if (!locked) {
            scooterRepository.unlocked(scooterCode);
        } else if (hubId != null) {
            scooterRepository.lockedAt(scooterCode, hubId);
        }
    }

    private void followUse(Use use, Instant recordedAt, boolean locked, String hubId) {
        Instant now = clock.instant();
        // Transferred just before the pick-up (US11): a reading that still names the old hub does not say where it is.
        String hub = use.getScooter().wasMovedFrom(hubId) ? null : hubId;
        if (use.readingReceived(locked, hub, now)) {
            // A scooter whose clock runs ahead must not add delay to the use (BR8).
            uses.endByLock(use, recordedAt.isAfter(now) ? now : recordedAt);
        }
    }

    /**
     * Ends the use if its scooter has sent nothing since that instant, and opens a ticket so the franchisee
     * finds out where the scooter is. Returns whether the use ended.
     */
    public boolean endIfSilentSince(Long useId, Instant since) {
        Use use = useRepository.findByIdForUpdate(useId).orElse(null);
        if (use == null || !use.isActive() || use.getLastSignalAt().isAfter(since)) {
            return false;
        }
        String when = WHEN.format(use.getLastSignalAt().atZone(clock.getZone()));
        // The ticket first: with it open, the scooter goes to maintenance when the use ends (BR11).
        maintenance.openDetectedFault(
                use.getScooter().getCode(),
                "Sem sinal desde " + when + ", durante uma utilização: confirmar onde está a trotinete",
                use.getLastSignalAt());
        uses.endBySignalLoss(use);
        return true;
    }
}
