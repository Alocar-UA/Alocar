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
import java.util.Objects;

/**
 * US12 (BR10): something the telemetry of a scooter showed that the franchisee must look at. It stays
 * open until it is dealt with: a speeding alert is dismissed or becomes a maintenance ticket (US13); a
 * theft alert ends with the scooter recovered or lost. At most one open alert of each kind per scooter
 * (partial unique index of V17).
 */
@Entity
@Table(name = "scooter_alerts")
public class ScooterAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scooter_id")
    private Scooter scooter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AlertKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AlertStatus status;

    /** When the reading that raised the alert was taken. */
    @Column(name = "opened_at", nullable = false)
    private Instant openedAt;

    /** Where the scooter was in that reading. */
    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    /** SPEEDING: the speed of that reading; null for THEFT. */
    @Column(name = "speed_kmh")
    private Double speedKmh;

    @Column(name = "closed_at")
    private Instant closedAt;

    /** TICKET_OPENED: the maintenance ticket the alert became. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ticket_id")
    private MaintenanceTicket ticket;

    @Version
    private long version;

    protected ScooterAlert() {
        // required by JPA
    }

    private ScooterAlert(Scooter scooter, AlertKind kind, GeoPoint position, Double speedKmh, Instant openedAt) {
        this.scooter = Objects.requireNonNull(scooter, "scooter");
        this.kind = kind;
        this.status = AlertStatus.OPEN;
        this.latitude = position.latitude();
        this.longitude = position.longitude();
        this.speedKmh = speedKmh;
        this.openedAt = Objects.requireNonNull(openedAt, "openedAt");
    }

    public static ScooterAlert speeding(Scooter scooter, GeoPoint position, double speedKmh, Instant at) {
        return new ScooterAlert(scooter, AlertKind.SPEEDING, position, speedKmh, at);
    }

    public static ScooterAlert theft(Scooter scooter, GeoPoint position, Instant at) {
        return new ScooterAlert(scooter, AlertKind.THEFT, position, null, at);
    }

    public boolean isOpen() {
        return status == AlertStatus.OPEN;
    }

    /** SPEEDING: the franchisee saw it and closes it without a ticket. */
    public void dismiss(Instant at) {
        close(AlertKind.SPEEDING, AlertStatus.DISMISSED, at);
    }

    /** SPEEDING: the franchisee sent the scooter to maintenance; the alert points to that ticket. */
    public void ticketOpened(MaintenanceTicket maintenanceTicket, Instant at) {
        close(AlertKind.SPEEDING, AlertStatus.TICKET_OPENED, at);
        this.ticket = Objects.requireNonNull(maintenanceTicket, "ticket");
    }

    /** THEFT: the scooter is back at its hub, by itself or found by the franchisee. */
    public void recover(Instant at) {
        close(AlertKind.THEFT, AlertStatus.RECOVERED, at);
    }

    /** THEFT: the franchisee gave the scooter up. */
    public void markLost(Instant at) {
        close(AlertKind.THEFT, AlertStatus.LOST, at);
    }

    private void close(AlertKind expected, AlertStatus outcome, Instant at) {
        if (kind != expected) {
            throw new IllegalStateException("A " + kind + " alert cannot end as " + outcome);
        }
        if (!isOpen()) {
            throw new IllegalStateException("Alert " + id + " is already closed");
        }
        if (at.isBefore(openedAt)) {
            throw new IllegalArgumentException("An alert is not closed before it was opened");
        }
        status = outcome;
        closedAt = at;
    }

    public Long getId() {
        return id;
    }

    public Scooter getScooter() {
        return scooter;
    }

    public AlertKind getKind() {
        return kind;
    }

    public AlertStatus getStatus() {
        return status;
    }

    public Instant getOpenedAt() {
        return openedAt;
    }

    public GeoPoint getPosition() {
        return new GeoPoint(latitude, longitude);
    }

    public Double getSpeedKmh() {
        return speedKmh;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public MaintenanceTicket getTicket() {
        return ticket;
    }
}
