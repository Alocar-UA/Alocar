package pt.ua.tqs.alocar.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * BR9 (SCRUM-362): the last position a scooter reported, one row per scooter. It is written only by
 * {@link ScooterPositionRepository#moveTo}, which never moves it back in time.
 */
@Entity
@Table(name = "scooter_positions")
public class ScooterPosition {

    @Id
    @Column(name = "scooter_id")
    private Long scooterId;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    @Column(name = "speed_kmh")
    private Double speedKmh;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    protected ScooterPosition() {
        // required by JPA
    }

    public Long getScooterId() {
        return scooterId;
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

    public Instant getRecordedAt() {
        return recordedAt;
    }
}
