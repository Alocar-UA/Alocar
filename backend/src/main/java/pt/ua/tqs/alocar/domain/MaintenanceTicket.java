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
 * US13 (UC9): the repair of a scooter whose fault was reported (US07, UC5). It has a deadline and
 * stays open until the technician repairs the scooter and closes it; while it is open the scooter
 * is in maintenance and cannot be picked up (BR11).
 */
@Entity
@Table(name = "maintenance_tickets")
public class MaintenanceTicket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scooter_id")
    private Scooter scooter;

    @Column(nullable = false, length = 500)
    private String description;

    @Column(name = "opened_at", nullable = false)
    private Instant openedAt;

    @Column(nullable = false)
    private Instant deadline;

    @Column(name = "closed_at")
    private Instant closedAt;

    protected MaintenanceTicket() {
        // required by JPA
    }

    private MaintenanceTicket(Scooter scooter, String description, Instant openedAt, Instant deadline) {
        this.scooter = scooter;
        this.description = description;
        this.openedAt = openedAt;
        this.deadline = deadline;
    }

    /** Opens a ticket for a scooter that has just gone to maintenance, with the policy's deadline. */
    public static MaintenanceTicket open(
            Scooter scooter, String description, Instant openedAt, MaintenancePolicy policy) {
        return new MaintenanceTicket(scooter, description, openedAt, policy.deadlineFor(openedAt));
    }

    /** UC9: the technician repaired the scooter. */
    public void close(Instant at) {
        if (!isOpen()) {
            throw new IllegalStateException("Ticket " + id + " is already closed");
        }
        if (at.isBefore(openedAt)) {
            throw new IllegalArgumentException("A ticket is not closed before it was opened");
        }
        closedAt = at;
    }

    public boolean isOpen() {
        return closedAt == null;
    }

    public Long getId() {
        return id;
    }

    public Scooter getScooter() {
        return scooter;
    }

    public String getDescription() {
        return description;
    }

    public Instant getOpenedAt() {
        return openedAt;
    }

    public Instant getDeadline() {
        return deadline;
    }

    public Instant getClosedAt() {
        return closedAt;
    }
}
