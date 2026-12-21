package pt.ua.tqs.alocar.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

@Entity
@Table(name = "scooters")
public class Scooter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String code;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hub_id")
    private Hub hub;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ScooterStatus status;

    /**
     * US04: the hub where the scooter last said it was locked, by the id the fleet gives to it
     * ({@link ScooterRepository#lockedAt}); null until it says so, and again after a transfer.
     */
    @Column(name = "docked_at", insertable = false, updatable = false)
    private String dockedAt;

    /**
     * US04 and US11: the hub it was locked at when it was transferred, until it is unlocked or locked at another:
     * a reading may still name it before the fleet knows of the transfer ({@link ScooterRepository#movedAway}).
     */
    @Column(name = "moved_from_dock", insertable = false, updatable = false)
    private String movedFromDock;

    /** Optimistic lock, so two residents cannot pick up the same scooter at once. */
    @Version
    private long version;

    protected Scooter() {
        // required by JPA
    }

    public Scooter(String code, Hub hub, ScooterStatus status) {
        this.code = code;
        this.hub = hub;
        this.status = status;
    }

    public boolean isAvailable() {
        return status == ScooterStatus.AVAILABLE;
    }

    public void pickUp() {
        if (!isAvailable()) {
            throw new IllegalStateException("Scooter " + code + " is not available");
        }
        status = ScooterStatus.IN_USE;
    }

    public void giveBack() {
        if (status != ScooterStatus.IN_USE) {
            throw new IllegalStateException("Scooter " + code + " is not in use");
        }
        status = ScooterStatus.AVAILABLE;
    }

    /**
     * SCRUM-362 (BR11): the scooter detected a fault during the use, so its ticket is already open;
     * when it is returned it goes to maintenance instead of being available.
     */
    public void giveBackForRepair() {
        if (status != ScooterStatus.IN_USE) {
            throw new IllegalStateException("Scooter " + code + " is not in use");
        }
        status = ScooterStatus.MAINTENANCE;
    }

    /**
     * US07 (UC5): the scooter has a fault, so it goes to maintenance and cannot be picked up until its
     * ticket is closed (BR11). Only an available scooter can be reported
     * (Product Specs §3.3).
     */
    public void reportFault() {
        if (!isAvailable()) {
            throw new IllegalStateException("Scooter " + code + " is not available");
        }
        status = ScooterStatus.MAINTENANCE;
    }

    /**
     * US13 (UC9): the technician repaired the scooter and closed its ticket, so it is available again
     * (BR11). Only a scooter in maintenance is repaired.
     */
    public void repair() {
        if (status != ScooterStatus.MAINTENANCE) {
            throw new IllegalStateException("Scooter " + code + " is not in maintenance");
        }
        status = ScooterStatus.AVAILABLE;
    }

    /** US12 (BR10): an available scooter was seen away from its hub, so it may have been stolen. */
    public void flagPossibleTheft() {
        if (!isAvailable()) {
            throw new IllegalStateException("Scooter " + code + " is not available");
        }
        status = ScooterStatus.POSSIBLE_THEFT;
    }

    /** US12 (BR10): the scooter that may have been stolen is back, so it is available again. */
    public void recover() {
        requirePossibleTheft();
        status = ScooterStatus.AVAILABLE;
    }

    /** US12 (BR10): the franchisee gave up the scooter that may have been stolen. */
    public void retire() {
        requirePossibleTheft();
        status = ScooterStatus.RETIRED;
    }

    /** US12: the resident never returned the scooter and the franchisee declared it lost. */
    public void declareLost() {
        if (status != ScooterStatus.IN_USE) {
            throw new IllegalStateException("Scooter " + code + " is not in use");
        }
        status = ScooterStatus.RETIRED;
    }

    /** US12: the lost scooter came back intact, so it is available again at its hub. */
    public void returnFound() {
        if (status != ScooterStatus.RETIRED) {
            throw new IllegalStateException("Scooter " + code + " is not retired");
        }
        status = ScooterStatus.AVAILABLE;
    }

    private void requirePossibleTheft() {
        if (status != ScooterStatus.POSSIBLE_THEFT) {
            throw new IllegalStateException("Scooter " + code + " is not flagged as possibly stolen");
        }
    }

    /**
     * US11 (UC8): moves an available scooter to a hub of another subfleet of the same franchise
     * (BR1) and returns the record of the transfer. The target hub's capacity is checked by the
     * caller, who knows how many scooters are there.
     */
    public ScooterTransfer transferTo(Hub target, Instant at) {
        if (target == hub || (target.getId() != null && target.getId().equals(hub.getId()))) {
            throw new IllegalArgumentException("Scooter " + code + " is already at this hub");
        }
        if (!hub.isInSameFranchiseAs(target)) {
            throw new IllegalArgumentException("BR1: scooter " + code + " can only move within its franchise");
        }
        if (!isAvailable()) {
            throw new IllegalStateException("Scooter " + code + " is not available");
        }
        Hub from = hub;
        hub = target;
        return new ScooterTransfer(this, from, target, at);
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public Hub getHub() {
        return hub;
    }

    public String getDockedAt() {
        return dockedAt;
    }

    /** Whether a reading that names this hub is from before the scooter was transferred. */
    public boolean wasMovedFrom(String hubId) {
        return movedFromDock != null && movedFromDock.equals(hubId);
    }

    public ScooterStatus getStatus() {
        return status;
    }
}
