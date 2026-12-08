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

/**
 * US15 (UC7): a pick-up refused because the chosen scooter was no longer available, at the hub where the
 * scooter was. It counts as a request refused for lack of scooters in that hub's subfleet. The resident
 * is not kept: the indicator only counts refusals.
 */
@Entity
@Table(name = "pick_up_refusals")
public class PickUpRefusal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hub_id")
    private Hub hub;

    @Column(name = "refused_at", nullable = false)
    private Instant refusedAt;

    protected PickUpRefusal() {
        // required by JPA
    }

    public PickUpRefusal(Hub hub, Instant refusedAt) {
        this.hub = hub;
        this.refusedAt = refusedAt;
    }

    public Long getId() {
        return id;
    }

    public Hub getHub() {
        return hub;
    }

    public Instant getRefusedAt() {
        return refusedAt;
    }
}
