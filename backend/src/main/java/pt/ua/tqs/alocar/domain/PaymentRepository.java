package pt.ua.tqs.alocar.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    /** US06: the resident's payments, most recent first; loads the use's scooter for its code. */
    @EntityGraph(attributePaths = {"use", "use.scooter"})
    List<Payment> findByResidentIdOrderByCreatedAtDescIdDesc(Long residentId);

    /** US12: the payment of that kind of a use (a use has at most one loss fine). */
    Optional<Payment> findByUseIdAndKind(Long useId, PaymentKind kind);
}
