package pt.ua.tqs.alocar.domain;

import java.time.Duration;
import java.time.Instant;

/**
 * What happens when a resident does not return the scooter on time (US12; all values
 * decided by the PO on 13/12/2026, alocar.pricing.*). The late fine of BR8 stops growing at a cap. From
 * {@code lostAfter} past the expected end the franchisee may declare the scooter lost, which adds the
 * loss fine; if the scooter comes back intact within {@code waiverWindow} of that, the franchisee may
 * waive the loss fine.
 */
public record LateReturnPolicy(long maxLateFineCents, Duration lostAfter, long lossFineCents, Duration waiverWindow) {

    public LateReturnPolicy {
        if (maxLateFineCents < 0 || lossFineCents < 0) {
            throw new IllegalArgumentException("Fines cannot be negative");
        }
        if (lostAfter == null || lostAfter.isZero() || lostAfter.isNegative()) {
            throw new IllegalArgumentException("The delay before a scooter is lost must be positive");
        }
        if (waiverWindow == null || waiverWindow.isNegative()) {
            throw new IllegalArgumentException("The waiver window cannot be negative");
        }
    }

    /** BR8 with a cap: the late fine never goes above {@code maxLateFineCents}. */
    public long capLateFine(long lateFineCents) {
        return Math.min(lateFineCents, maxLateFineCents);
    }

    public boolean mayDeclareLost(Duration delay) {
        return delay.compareTo(lostAfter) >= 0;
    }

    public boolean mayWaiveLossFine(Instant declaredLostAt, Instant now) {
        return !now.isAfter(declaredLostAt.plus(waiverWindow));
    }
}
