package pt.ua.tqs.alocar.domain;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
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

    /** US12: a use with its resident, scooter and hub, to show it after the transaction. */
    @EntityGraph(attributePaths = {"resident", "scooter", "hub"})
    @Query("select u from Use u where u.id = :id")
    Optional<Use> findWithResidentById(Long id);

    /** US12: the uses of a franchise still not returned whose expected end was at or before that instant. */
    @Query("""
            select u from Use u join fetch u.scooter join fetch u.hub h join fetch u.resident
            where h.subfleet.franchise.id = :franchiseId and u.endedAt is null and u.expectedEndAt <= :endedBy
            order by u.expectedEndAt, u.id""")
    List<Use> findNotReturnedOfFranchise(Long franchiseId, Instant endedBy);

    /** US12: the same, for one residence (subfleet). */
    @Query("""
            select u from Use u join fetch u.scooter join fetch u.hub h join fetch u.resident
            where h.subfleet.id = :subfleetId and u.endedAt is null and u.expectedEndAt <= :endedBy
            order by u.expectedEndAt, u.id""")
    List<Use> findNotReturnedOfSubfleet(Long subfleetId, Instant endedBy);

    /**
     * US12: the uses of a franchise whose scooter was declared lost since that instant and whose loss fine
     * is in one of those states (PAID or DECLINED: it may still be waived), the most recent first.
     */
    @Query("""
            select u from Use u join fetch u.scooter join fetch u.hub h join fetch u.resident
            where h.subfleet.franchise.id = :franchiseId and u.lostAt >= :since
              and exists (select p from Payment p where p.use = u and p.kind = :kind and p.status in :statuses)
            order by u.lostAt desc, u.id desc""")
    List<Use> findLostOfFranchise(
            Long franchiseId, Instant since, PaymentKind kind, Collection<PaymentStatus> statuses);

    /**
     * SCRUM-1019: the uses of a franchise whose loss fine was waived (in one of those states) while their
     * scooter is still in that state (retired: its hub had no place for it), the oldest loss first.
     */
    @Query("""
            select u from Use u join fetch u.scooter s join fetch u.hub h join fetch u.resident
            where h.subfleet.franchise.id = :franchiseId and u.lostAt is not null and s.status = :scooterStatus
              and exists (select p from Payment p where p.use = u and p.kind = :kind and p.status in :statuses)
            order by u.lostAt, u.id""")
    List<Use> findWaitingForAPlaceOfFranchise(
            Long franchiseId, PaymentKind kind, Collection<PaymentStatus> statuses, ScooterStatus scooterStatus);

    /** SCRUM-1019: the same, for one residence (subfleet). */
    @Query("""
            select u from Use u join fetch u.scooter s join fetch u.hub h join fetch u.resident
            where h.subfleet.id = :subfleetId and u.lostAt is not null and s.status = :scooterStatus
              and exists (select p from Payment p where p.use = u and p.kind = :kind and p.status in :statuses)
            order by u.lostAt, u.id""")
    List<Use> findWaitingForAPlaceOfSubfleet(
            Long subfleetId, PaymentKind kind, Collection<PaymentStatus> statuses, ScooterStatus scooterStatus);

    /** US12: the same, for one residence (subfleet). */
    @Query("""
            select u from Use u join fetch u.scooter join fetch u.hub h join fetch u.resident
            where h.subfleet.id = :subfleetId and u.lostAt >= :since
              and exists (select p from Payment p where p.use = u and p.kind = :kind and p.status in :statuses)
            order by u.lostAt desc, u.id desc""")
    List<Use> findLostOfSubfleet(
            Long subfleetId, Instant since, PaymentKind kind, Collection<PaymentStatus> statuses);

    /** US04: the use in progress of a scooter, locked as below, so its lock and the app end it only once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Use u join fetch u.scooter s where s.code = :code and u.endedAt is null")
    Optional<Use> findActiveByScooterCodeForUpdate(String code);

    /** US04: the uses in progress whose scooter has sent nothing since that instant. */
    @Query("select u.id from Use u where u.endedAt is null and u.lastSignalAt <= :since order by u.id")
    List<Long> findActiveIdsSilentSince(Instant since);

    /** Locks the row so two returns of the same use run one after the other (one fine, one charge). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Use u join fetch u.scooter where u.id = :id")
    Optional<Use> findByIdForUpdate(Long id);
}
