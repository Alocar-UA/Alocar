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
import java.time.Instant;

/** US11: a scooter moved by the franchisee from one hub to another of the same franchise (BR1). */
@Entity
@Table(name = "scooter_transfers")
public class ScooterTransfer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scooter_id")
    private Scooter scooter;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "from_hub_id")
    private Hub fromHub;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "to_hub_id")
    private Hub toHub;

    @Column(name = "transferred_at", nullable = false)
    private Instant transferredAt;

    protected ScooterTransfer() {
        // required by JPA
    }

    ScooterTransfer(Scooter scooter, Hub fromHub, Hub toHub, Instant transferredAt) {
        this.scooter = scooter;
        this.fromHub = fromHub;
        this.toHub = toHub;
        this.transferredAt = transferredAt;
    }

    public Long getId() {
        return id;
    }

    public Scooter getScooter() {
        return scooter;
    }

    public Hub getFromHub() {
        return fromHub;
    }

    public Hub getToHub() {
        return toHub;
    }

    public Instant getTransferredAt() {
        return transferredAt;
    }
}
