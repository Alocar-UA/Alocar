package pt.ua.tqs.alocar.domain;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScooterTransferRepository extends JpaRepository<ScooterTransfer, Long> {

    /** Most recent first; loads the scooter and hubs, which the history shows. */
    @EntityGraph(attributePaths = {"scooter", "fromHub", "toHub"})
    List<ScooterTransfer> findByScooterIdOrderByTransferredAtDescIdDesc(Long scooterId);
}
