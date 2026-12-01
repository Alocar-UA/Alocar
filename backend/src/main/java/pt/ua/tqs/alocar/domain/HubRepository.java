package pt.ua.tqs.alocar.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
