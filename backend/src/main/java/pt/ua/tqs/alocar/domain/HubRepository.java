package pt.ua.tqs.alocar.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface HubRepository extends JpaRepository<Hub, Long> {

    List<Hub> findAllByOrderByNameAsc();

    /** US11: hub names are unique within the franchise, whatever the case. */
    boolean existsBySubfleetFranchiseIdAndNameIgnoreCase(Long franchiseId, String name);

    /** Loads the subfleet too: the franchisee's lists show it after the transaction has closed. */
    @EntityGraph(attributePaths = "subfleet")
    List<Hub> findBySubfleetIdOrderByNameAsc(Long subfleetId);

    @EntityGraph(attributePaths = "subfleet")
    List<Hub> findBySubfleetFranchiseIdOrderByNameAsc(Long franchiseId);

    /** Locks the hub so changes to it run one after the other (US09 hours, US11 last place). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from Hub h join fetch h.subfleet where h.id = :id")
    Optional<Hub> findByIdForUpdate(Long id);

    /**
     * US04: keeps the id the fleet gives to this hub, the first time a scooter parked here reports it. An id
     * that already names another hub is not taken: that scooter was moved in the app but not on the street.
     */
    @Modifying
    @Query("""
            update Hub h set h.fleetHubId = :fleetHubId
            where h.id = :hubId and h.fleetHubId is null
              and not exists (select other.id from Hub other where other.fleetHubId = :fleetHubId)""")
    int learnFleetHubId(Long hubId, String fleetHubId);
}
