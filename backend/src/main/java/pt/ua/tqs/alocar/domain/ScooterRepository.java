package pt.ua.tqs.alocar.domain;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ScooterRepository extends JpaRepository<Scooter, Long> {

    /**
     * US03: locks the scooter, so of two residents picking it up at once the second sees it in use (BR3).
     * US04: a fault detected during the return waits for it (BR11).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Scooter s where s.id = :id")
    Optional<Scooter> findByIdForUpdate(Long id);

    /** BR11: locks the scooter, so a fault detected during a pick-up or a return waits for it. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Scooter s where s.code = :code")
    Optional<Scooter> findByCodeForUpdate(String code);

    /**
     * US04: keeps the hub where the scooter says it is locked, by the id the fleet gives to it, unless it is the
     * one it was just transferred from. It writes only when that changes, so the readings of a parked scooter
     * (one every 5 s, BR9) lock nothing.
     */
    @Modifying
    @Query("""
            update Scooter s set s.dockedAt = :hub, s.movedFromDock = null
            where s.code = :code and (s.dockedAt is null or s.dockedAt <> :hub)
              and (s.movedFromDock is null or s.movedFromDock <> :hub)""")
    int lockedAt(String code, String hub);

    /** US04: once unlocked, a transferred scooter may be locked at any hub, the old one too. */
    @Modifying
    @Query("update Scooter s set s.movedFromDock = null where s.code = :code and s.movedFromDock is not null")
    int unlocked(String code);

    /**
     * US04 and US11: the scooter was transferred, so the hub where it last said it was locked is not its hub any
     * more. The next reading that names another one says which it is; until then a use that starts does not know it.
     */
    @Modifying
    @Query("update Scooter s set s.movedFromDock = s.dockedAt, s.dockedAt = null where s.id = :id")
    int movedAway(Long id);

    /** US12: the scooters of a franchise, for its live map. */
    @EntityGraph(attributePaths = "hub")
    List<Scooter> findByHubSubfleetFranchiseIdOrderByCodeAsc(Long franchiseId);

    /** US12: the scooters of a residence (subfleet), for its manager's map. */
    @EntityGraph(attributePaths = "hub")
    List<Scooter> findByHubSubfleetIdOrderByCodeAsc(Long subfleetId);

    /** SCRUM-362: the telemetry names a scooter by its code (TR-001). */
    Optional<Scooter> findByCode(String code);

    /** SCRUM-362: every scooter, with its hub loaded: the fleet simulator is told where each one is. */
    @EntityGraph(attributePaths = "hub")
    List<Scooter> findAllByOrderByIdAsc();

    List<Scooter> findByHubIdOrderByCodeAsc(Long hubId);

    List<Scooter> findByHubIdInOrderByCodeAsc(Collection<Long> hubIds);

    long countByHubIdAndStatus(Long hubId, ScooterStatus status);

    /** US11 and US12: the scooters at the hub not in that state (a retired one left the fleet). */
    long countByHubIdAndStatusNot(Long hubId, ScooterStatus excluded);

    /** Scooters in a given state across the whole network (metric alocar.scooters.available). */
    long countByStatus(ScooterStatus status);

    /** US11: the number in the code of the next scooter the franchisee registers (TR-007, ...). */
    @Query(value = "select nextval('scooter_code_seq')", nativeQuery = true)
    long nextCodeNumber();
}
