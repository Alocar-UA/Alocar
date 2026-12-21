package pt.ua.tqs.alocar.domain;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ResidentRepository extends JpaRepository<Resident, Long> {

    boolean existsByEmail(String email);

    /** US03: locks the resident, so two pick-ups of theirs run one after the other (BR6). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Resident r where r.id = :id")
    Optional<Resident> findByIdForUpdate(Long id);
}
