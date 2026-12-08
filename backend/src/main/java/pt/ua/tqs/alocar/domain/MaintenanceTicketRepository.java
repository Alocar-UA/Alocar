package pt.ua.tqs.alocar.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MaintenanceTicketRepository extends JpaRepository<MaintenanceTicket, Long> {

    /** A ticket with its scooter and hub, so they can be shown after the transaction. */
    @EntityGraph(attributePaths = {"scooter", "scooter.hub"})
    @Query("SELECT t FROM MaintenanceTicket t WHERE t.id = :id")
    Optional<MaintenanceTicket> findWithScooterById(Long id);

    /** US13: the open tickets of a franchise, the most urgent first. */
    @EntityGraph(attributePaths = {"scooter", "scooter.hub"})
    @Query("""
            SELECT t FROM MaintenanceTicket t
            WHERE t.scooter.hub.subfleet.franchise.id = :franchiseId AND t.closedAt IS NULL
            ORDER BY t.deadline, t.id""")
    List<MaintenanceTicket> findOpenOfFranchise(Long franchiseId);

    /** BR11: whether the scooter has an open ticket (at most one, by the partial unique index of V15). */
    boolean existsByScooterIdAndClosedAtIsNull(Long scooterId);

    /** SCRUM-362: whether a ticket of the scooter was closed at that moment or later. */
    boolean existsByScooterIdAndClosedAtGreaterThanEqual(Long scooterId, Instant at);
    /** BR12: the open tickets of one residence (subfleet), for its manager, the most urgent first. */
    @EntityGraph(attributePaths = {"scooter", "scooter.hub"})
    @Query("""
            SELECT t FROM MaintenanceTicket t
            WHERE t.scooter.hub.subfleet.id = :subfleetId AND t.closedAt IS NULL
            ORDER BY t.deadline, t.id""")
    List<MaintenanceTicket> findOpenOfSubfleet(Long subfleetId);
}
