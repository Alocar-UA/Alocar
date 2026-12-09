package pt.ua.tqs.alocar.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ScooterAlertRepository extends JpaRepository<ScooterAlert, Long> {

    /** The open alert of that kind of a scooter, if there is one (at most one, by the index of V17). */
    Optional<ScooterAlert> findByScooterIdAndKindAndStatus(Long scooterId, AlertKind kind, AlertStatus status);

    /** An alert with its scooter and hub, so they can be shown after the transaction. */
    @EntityGraph(attributePaths = {"scooter", "scooter.hub"})
    @Query("SELECT a FROM ScooterAlert a WHERE a.id = :id")
    Optional<ScooterAlert> findWithScooterById(Long id);

    /** US12: the alerts of a franchise in that status, the most recent first. */
    @EntityGraph(attributePaths = {"scooter", "scooter.hub"})
    @Query("""
            SELECT a FROM ScooterAlert a
            WHERE a.scooter.hub.subfleet.franchise.id = :franchiseId AND a.status = :status
            ORDER BY a.openedAt DESC, a.id DESC""")
    List<ScooterAlert> findOfFranchise(Long franchiseId, AlertStatus status);

    /** US12: the alerts of a residence in that status, for its manager (read only), the most recent first. */
    @EntityGraph(attributePaths = {"scooter", "scooter.hub"})
    @Query("""
            SELECT a FROM ScooterAlert a
            WHERE a.scooter.hub.subfleet.id = :subfleetId AND a.status = :status
            ORDER BY a.openedAt DESC, a.id DESC""")
    List<ScooterAlert> findOfSubfleet(Long subfleetId, AlertStatus status);
}
