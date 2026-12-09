package pt.ua.tqs.alocar.domain;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface TelemetryReadingRepository extends JpaRepository<TelemetryReading, Long> {

    /** US12: the route of a scooter between two instants (both included), the oldest reading first. */
    List<TelemetryReading> findByScooterIdAndRecordedAtBetweenOrderByRecordedAtAsc(
            Long scooterId, Instant from, Instant to);

    /** SCRUM-362: deletes the readings recorded before the cutoff; returns how many. */
    @Transactional
    @Modifying
    @Query("DELETE FROM TelemetryReading r WHERE r.recordedAt < :cutoff")
    int deleteRecordedBefore(Instant cutoff);
}
