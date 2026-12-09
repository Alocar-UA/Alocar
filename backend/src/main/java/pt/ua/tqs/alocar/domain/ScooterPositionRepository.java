package pt.ua.tqs.alocar.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.transaction.annotation.Transactional;

public interface ScooterPositionRepository extends Repository<ScooterPosition, Long> {

    Optional<ScooterPosition> findById(Long scooterId);

    /** US12: the last positions of these scooters (those that never reported have none). */
    List<ScooterPosition> findByScooterIdIn(Collection<Long> scooterIds);

    /**
     * BR9: places the scooter at the position of a reading, unless it already has one recorded at the
     * same moment or later. In one statement, so a repeated delivery (MQTT QoS 1) or an old retained
     * message is detected without a race. Returns 1 if the position moved, 0 if the reading is not new.
     */
    @Transactional
    @Modifying
    @Query(
            nativeQuery = true,
            value = """
                    INSERT INTO scooter_positions (scooter_id, latitude, longitude, speed_kmh, recorded_at)
                    VALUES (:scooterId, :latitude, :longitude, :speedKmh, :recordedAt)
                    ON CONFLICT (scooter_id) DO UPDATE
                       SET latitude = EXCLUDED.latitude,
                           longitude = EXCLUDED.longitude,
                           speed_kmh = EXCLUDED.speed_kmh,
                           recorded_at = EXCLUDED.recorded_at
                     WHERE scooter_positions.recorded_at < EXCLUDED.recorded_at""")
    int moveTo(long scooterId, double latitude, double longitude, Double speedKmh, Instant recordedAt);
}
