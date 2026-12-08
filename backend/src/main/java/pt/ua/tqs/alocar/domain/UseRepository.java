package pt.ua.tqs.alocar.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface UseRepository extends JpaRepository<Use, Long> {

    boolean existsByResidentIdAndEndedAtIsNull(Long residentId);

    /** Uses in progress across the whole network (metric alocar.uses.active). */
    long countByEndedAtIsNull();

    /** Loads the scooter too: responses show its code after the transaction has closed. */
    @Override
    @EntityGraph(attributePaths = "scooter")
    Optional<Use> findById(Long id);

    @EntityGraph(attributePaths = "scooter")
    List<Use> findByResidentIdOrderByStartedAtDesc(Long residentId);

    /** UC6: the uses in progress at a hub, to warn them when its hours change. */
    List<Use> findByHubIdAndEndedAtIsNull(Long hubId);

    /** Locks the row so two returns of the same use run one after the other (one fine, one charge). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Use u join fetch u.scooter where u.id = :id")
    Optional<Use> findByIdForUpdate(Long id);
}
