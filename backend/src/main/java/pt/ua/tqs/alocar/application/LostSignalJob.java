package pt.ua.tqs.alocar.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import pt.ua.tqs.alocar.application.port.FleetLink;
import pt.ua.tqs.alocar.domain.UseRepository;

/**
 * US04 (BR7): ends the uses whose scooter has sent no signal for alocar.uses.signal-lost-after («proposta»).
 *
 * <p>Only while the app has itself been receiving the telemetry for that long: after a restart, or with the
 * broker down, every scooter looks silent and no use may end because of it.
 */
@Component
public class LostSignalJob {

    private static final Logger LOG = LoggerFactory.getLogger(LostSignalJob.class);

    private final UseRepository uses;
    private final DockingService docking;
    private final Optional<FleetLink> link;
    private final Duration lostAfter;
    private final Clock clock;

    /** {@code link} is empty when the backend runs without telemetry (alocar.telemetry.mqtt.enabled=false). */
    public LostSignalJob(
            UseRepository uses,
            DockingService docking,
            Optional<FleetLink> link,
            @Value("${alocar.uses.signal-lost-after}") Duration lostAfter,
            Clock clock) {
        this.uses = uses;
        this.docking = docking;
        this.link = link;
        this.lostAfter = lostAfter;
        this.clock = clock;
    }

    /** Returns how many uses ended. */
    @Scheduled(fixedDelayString = "${alocar.uses.signal-check-every}")
    public int endUsesWithoutSignal() {
        Instant silentSince = clock.instant().minus(lostAfter);
        boolean listening = link.flatMap(FleetLink::connectedSince)
                .filter(since -> !since.isAfter(silentSince))
                .isPresent();
        if (!listening) {
            return 0;
        }
        int ended = 0;
        for (Long useId : uses.findActiveIdsSilentSince(silentSince)) {
            try {
                if (docking.endIfSilentSince(useId, silentSince)) {
                    ended++;
                }
            } catch (RuntimeException e) {
                LOG.error("Use {} without signal could not be ended; it is tried again later", useId, e);
            }
        }
        return ended;
    }
}
