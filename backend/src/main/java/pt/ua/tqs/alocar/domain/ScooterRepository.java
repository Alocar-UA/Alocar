package pt.ua.tqs.alocar.domain;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ScooterRepository extends JpaRepository<Scooter, Long> {

    List<Scooter> findByHubIdOrderByCodeAsc(Long hubId);

    List<Scooter> findByHubIdInOrderByCodeAsc(Collection<Long> hubIds);

    long countByHubIdAndStatus(Long hubId, ScooterStatus status);

    /** US11: every scooter at the hub counts for its capacity, whatever its state. */
    long countByHubId(Long hubId);

    /** Scooters in a given state across the whole network (metric alocar.scooters.available). */
    long countByStatus(ScooterStatus status);

    /** US11: the number in the code of the next scooter the franchisee registers (TR-007, ...). */
    @Query(value = "select nextval('scooter_code_seq')", nativeQuery = true)
    long nextCodeNumber();
}
