package pt.ua.tqs.alocar.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * US04 (BR7): since when the app has been hearing the fleet, any scooter of it. If none is heard (the simulator
 * or the broker stopped, or the app has just started), the silence is not of the scooter in use, so no use may
 * end because of it ({@link LostSignalJob}).
 *
 * <p>A scooter sends a reading every 5 s (BR9), so a fifth of alocar.uses.signal-lost-after (1 minute) without
 * any is a silence of the whole fleet. It is kept in memory: a restart starts over, as it should.
 */
@Component
public class FleetSignal {

    private final Duration longestGap;
    private final Clock clock;
    private Instant since;
    private Instant last;

    public FleetSignal(@Value("${alocar.uses.signal-lost-after}") Duration lostAfter, Clock clock) {
        this.longestGap = lostAfter.dividedBy(5);
        this.clock = clock;
    }

    /** A reading of any scooter arrived. */
    public synchronized void heard() {
        Instant now = clock.instant();
        // The count also starts over if the server's clock is set back.
        if (hearingSince().isEmpty() || now.isBefore(since)) {
            since = now;
        }
        last = now;
    }

    /** Since when readings arrive, never more than {@link #longestGap} apart; empty while none does. */
    public synchronized Optional<Instant> hearingSince() {
        if (since == null || clock.instant().isAfter(last.plus(longestGap))) {
            return Optional.empty();
        }
        return Optional.of(since);
    }
}
