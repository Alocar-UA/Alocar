package pt.ua.tqs.alocar.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubfleetRepository extends JpaRepository<Subfleet, Long> {

    Optional<Subfleet> findByJoinToken(String joinToken);

    boolean existsByFranchiseIdAndName(Long franchiseId, String name);

    List<Subfleet> findByFranchiseIdOrderByNameAsc(Long franchiseId);
}
