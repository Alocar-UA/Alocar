package pt.ua.tqs.alocar.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** One use (utilização) of a scooter by a resident, from pick-up to return at the same hub. */
@Entity
@Table(name = "uses")
public class Use {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "resident_id")
    private Resident resident;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scooter_id")
    private Scooter scooter;

    /** Pick-up hub: where the scooter was when the use started; it must be returned there (BR7). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hub_id")
    private Hub hub;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(name = "expected_end_at", nullable = false)
    private Instant expectedEndAt;

    @Column(name = "amount_paid_cents", nullable = false)
    private long amountPaidCents;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "fine_cents")
    private Long fineCents;

    /** US14: the fine rate when the use started; empty on uses from before franchises had rates. */
    @Column(name = "fine_per_late_minute_cents", updatable = false)
    private Long finePerLateMinuteCents;

    /** US12: when the franchisee declared the scooter lost (the use ended then); null otherwise. */
    @Column(name = "lost_at")
    private Instant lostAt;

    /** UC6: the hub's hours changed during the use and it now closes before the expected end. */
    @Column(name = "hub_closes_before_expected_end", nullable = false)
    private boolean hubClosesBeforeExpectedEnd;

    /**
     * US04 (BR7): the hub where the scooter was locked at the pick-up, by the id the fleet gives to it; it must
     * be locked there again. Null if the scooter had not said it yet.
     */
    @Column(name = "pick_up_dock")
    private String pickUpDock;

    /** US04: the scooter was unlocked (or locked elsewhere) since the pick-up. */
    @Column(name = "left_hub", nullable = false)
    private boolean leftHub;

    /**
     * US04: when the server last got a reading of the scooter, or the pick-up while there was none. The
     * server's clock, not the scooter's, so a wrong clock does not look like a lost signal. Null only on uses
     * that ended before V21.
     */
    @Column(name = "last_signal_at")
    private Instant lastSignalAt;

    /** US04: the use ended because the scooter stopped sending its signal. */
    @Column(name = "signal_lost", nullable = false)
    private boolean signalLost;

    protected Use() {
        // required by JPA
    }

    public Use(Resident resident, Scooter scooter, Instant startedAt, int durationMinutes, long amountPaidCents) {
        if (durationMinutes <= 0) {
            throw new IllegalArgumentException("Duration must be positive");
        }
        this.resident = resident;
        this.scooter = scooter;
        this.hub = scooter.getHub();
        this.pickUpDock = scooter.getDockedAt();
        this.startedAt = startedAt;
        this.lastSignalAt = startedAt;
        this.durationMinutes = durationMinutes;
        this.expectedEndAt = startedAt.plus(Duration.ofMinutes(durationMinutes));
        this.amountPaidCents = amountPaidCents;
    }

    /** A use keeps the fine rate it starts with, even if the franchisee changes it meanwhile (US14). */
    public Use(
            Resident resident,
            Scooter scooter,
            Instant startedAt,
            int durationMinutes,
            long amountPaidCents,
            long finePerLateMinuteCents) {
        this(resident, scooter, startedAt, durationMinutes, amountPaidCents);
        this.finePerLateMinuteCents = finePerLateMinuteCents;
    }

    /** The tariff that fines this use: the given one, with the fine rate this use started with. */
    public Tariff fineTariff(Tariff network) {
        return finePerLateMinuteCents == null ? network : network.withFinePerLateMinute(finePerLateMinuteCents);
    }

    public boolean isActive() {
        return endedAt == null;
    }

    /** Delay at the given instant; zero when the scooter is returned on time. */
    public Duration delayAt(Instant instant) {
        Duration delay = Duration.between(expectedEndAt, instant);
        return delay.isNegative() ? Duration.ZERO : delay;
    }

    /**
     * US05 (UC3): ENDS_SOON from {@code before} the expected end, LATE from the expected end, and no
     * warning (null) earlier or once the scooter is returned.
     */
    public ReturnWarning returnWarningAt(Instant now, Duration before) {
        if (!isActive() || now.isBefore(expectedEndAt.minus(before))) {
            return null;
        }
        return now.isBefore(expectedEndAt) ? ReturnWarning.ENDS_SOON : ReturnWarning.LATE;
    }

    /**
     * US04 (BR7): a reading of the scooter during the use: whether it is locked, and at which hub, by the id the
     * fleet gives to it, or null if the scooter does not say. Unlocking it is what tells that it left. Returns
     * whether the scooter is back, locked at the hub where it was picked up.
     */
    public boolean readingReceived(boolean locked, String hubId, Instant receivedAt) {
        lastSignalAt = receivedAt;
        if (locked && hubId == null) {
            // Locked who knows where: it says neither that it left nor that it is back.
            return false;
        }
        if (!leftHub) {
            if (locked && pickUpDock == null) {
                pickUpDock = hubId;
            }
            leftHub = !locked || !hubId.equals(pickUpDock);
            return false;
        }
        // A scooter that never said where it was picked up: the first hub where it is locked, or the use
        // would never end.
        return locked && (pickUpDock == null || pickUpDock.equals(hubId));
    }

    public boolean hasLeftHub() {
        return leftHub;
    }

    public Instant getLastSignalAt() {
        return lastSignalAt;
    }

    /** US04: the use ends because the scooter stopped sending its signal. */
    public void signalWasLost() {
        signalLost = true;
    }

    public boolean isSignalLost() {
        return signalLost;
    }

    public void end(Instant endedAt, long fineCents) {
        if (!isActive()) {
            throw new IllegalStateException("Use already ended");
        }
        this.endedAt = endedAt;
        this.fineCents = fineCents;
    }

    /** US12: the scooter was not returned and the franchisee declared it lost; the use ends now. */
    public void declareLost(Instant at, long lateFineCents) {
        end(at, lateFineCents);
        lostAt = at;
    }

    public boolean isLost() {
        return lostAt != null;
    }

    public Instant getLostAt() {
        return lostAt;
    }

    /**
     * UC6: after the hub's hours change, a use in progress is not affected, but the resident is warned
     * when the hub no longer stays open from now (or from its opening later today, if it is closed now)
     * until the expected end. Ended or already late uses keep their current warning or lose it,
     * respectively.
     */
    public void reviewHubHours(Instant now, ZoneId zone) {
        if (!isActive()) {
            return;
        }
        if (!now.isBefore(expectedEndAt)) {
            hubClosesBeforeExpectedEnd = false;
            return;
        }
        LocalDateTime from = LocalDateTime.ofInstant(now, zone);
        LocalDateTime to = LocalDateTime.ofInstant(expectedEndAt, zone);
        if (!hub.isOpenAt(from) && hub.getOpeningTime() != null) {
            // Closed now, but the resident only needs the hub open from its opening to the return.
            LocalDateTime opening = to.toLocalDate().atTime(hub.getOpeningTime());
            if (opening.isAfter(from) && !opening.isAfter(to)) {
                from = opening;
            }
        }
        hubClosesBeforeExpectedEnd = !hub.coversPeriod(from, to);
    }

    public boolean hubClosesBeforeExpectedEnd() {
        return hubClosesBeforeExpectedEnd;
    }

    public Long getId() {
        return id;
    }

    public Resident getResident() {
        return resident;
    }

    public Scooter getScooter() {
        return scooter;
    }

    public Hub getHub() {
        return hub;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public Instant getExpectedEndAt() {
        return expectedEndAt;
    }

    public long getAmountPaidCents() {
        return amountPaidCents;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public Long getFineCents() {
        return fineCents;
    }
}
