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
import java.util.Objects;

/**
 * BR9 (SCRUM-362): where a scooter was and how fast it went at one moment, as its telemetry reported
 * it. Readings are kept for a limited time (alocar.telemetry.retention) and are the scooter's route.
 */
@Entity
@Table(name = "telemetry_readings")
public class TelemetryReading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scooter_id")
    private Scooter scooter;

    /** When the scooter took the reading. */
    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    /** Null when the scooter did not report it. */
    @Column(name = "speed_kmh")
    private Double speedKmh;

    /** When the backend received it. */
    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    protected TelemetryReading() {
        // required by JPA
    }

    public TelemetryReading(
            Scooter scooter, Instant recordedAt, double latitude, double longitude, Double speedKmh, Instant receivedAt) {
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new IllegalArgumentException("Position outside the Earth: " + latitude + ", " + longitude);
        }
        if (speedKmh != null && speedKmh < 0) {
            throw new IllegalArgumentException("Negative speed: " + speedKmh);
        }
        this.scooter = Objects.requireNonNull(scooter, "scooter");
        this.recordedAt = Objects.requireNonNull(recordedAt, "recordedAt");
        this.latitude = latitude;
        this.longitude = longitude;
        this.speedKmh = speedKmh;
        this.receivedAt = Objects.requireNonNull(receivedAt, "receivedAt");
    }

    public Long getId() {
        return id;
    }

    public Scooter getScooter() {
        return scooter;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public Double getSpeedKmh() {
        return speedKmh;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }
}
