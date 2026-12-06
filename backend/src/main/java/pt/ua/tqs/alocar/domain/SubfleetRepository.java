package pt.ua.tqs.alocar.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface SubfleetRepository extends JpaRepository<Subfleet, Long> {

    Optional<Subfleet> findByJoinToken(String joinToken);

    boolean existsByFranchiseIdAndName(Long franchiseId, String name);

    List<Subfleet> findByFranchiseIdOrderByNameAsc(Long franchiseId);

    /** Locks the row so two changes to the join link of a subfleet run one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Subfleet s where s.id = :id")
    Optional<Subfleet> findByIdForUpdate(Long id);
}
