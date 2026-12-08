package pt.ua.tqs.alocar.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByEmail(String email);

    Optional<Account> findByActivationTokenHash(String hash);

    Optional<Account> findBySubfleetIdAndRole(Long id, Role role);

    Optional<Account> findByFranchiseIdAndRole(Long id, Role role);

    Optional<Account> findByRoleAndEmail(Role role, String email);

    boolean existsByEmail(String email);

    /** The documented demonstration accounts that still have no password (pending links filtered by the caller). */
    List<Account> findByDemoTrueAndPasswordHashIsNull();
}
