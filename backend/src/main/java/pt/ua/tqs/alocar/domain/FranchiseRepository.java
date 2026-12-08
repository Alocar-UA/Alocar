package pt.ua.tqs.alocar.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface FranchiseRepository extends JpaRepository<Franchise, Long> {

    List<Franchise> findAllByOrderByCityAsc();

    /** US16: cities are compared ignoring case, like the unique index of V14. */
    boolean existsByCityIgnoreCase(String city);

    /** Locks the franchise so two hubs with the same name cannot be registered in it at once (US11). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Franchise f where f.id = :id")
    Optional<Franchise> findByIdForUpdate(Long id);
}
