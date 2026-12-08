package pt.ua.tqs.alocar.domain;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * UC7 / US15: the indicators of every subfleet of a franchise in one query, by subfleet name. A native
 * query because JPQL has no portable way to subtract two instants (the minutes of use).
 */
public interface SubfleetIndicatorsRepository extends Repository<Subfleet, Long> {

    /**
     * One row per subfleet of the franchise, also those with nothing in the period. Things count when
     * they happened in [{@code periodStart}, {@code periodEnd}); uses still going count until {@code now}.
     */
    @Query(
            nativeQuery = true,
            value = """
                    SELECT s.id AS "subfleetId",
                           s.name AS "subfleetName",
                           sc.scooters AS "scooters",
                           us.uses AS "uses",
                           us.used_minutes AS "usedMinutes",
                           pa.revenue_cents AS "revenueCents",
                           pa.fines_paid_cents AS "finesPaidCents",
                           pa.fines_owed_cents AS "finesOwedCents",
                           re.refused AS "refusedForLackOfScooters"
                      FROM subfleets s
                     CROSS JOIN LATERAL (
                           SELECT count(*) AS scooters
                             FROM scooters x
                             JOIN hubs h ON h.id = x.hub_id
                            WHERE h.subfleet_id = s.id) sc
                     CROSS JOIN LATERAL (
                           SELECT count(*) AS uses,
                                  CAST(coalesce(floor(sum(extract(EPOCH FROM greatest(
                                          coalesce(u.ended_at, :now) - u.started_at, INTERVAL '0 seconds'))) / 60), 0)
                                       AS BIGINT) AS used_minutes
                             FROM uses u
                             JOIN hubs h ON h.id = u.hub_id
                            WHERE h.subfleet_id = s.id
                              AND u.started_at >= :periodStart
                              AND u.started_at < :periodEnd) us
                     CROSS JOIN LATERAL (
                           SELECT CAST(coalesce(sum(p.amount_cents) FILTER (
                                          WHERE p.kind = 'USE' AND p.status = 'PAID'), 0) AS BIGINT) AS revenue_cents,
                                  CAST(coalesce(sum(p.amount_cents) FILTER (
                                          WHERE p.kind = 'FINE' AND p.status = 'PAID'), 0) AS BIGINT) AS fines_paid_cents,
                                  CAST(coalesce(sum(p.amount_cents) FILTER (
                                          WHERE p.kind = 'FINE' AND p.status = 'DECLINED'), 0) AS BIGINT) AS fines_owed_cents
                             FROM payments p
                             JOIN uses u ON u.id = p.use_id
                             JOIN hubs h ON h.id = u.hub_id
                            WHERE h.subfleet_id = s.id
                              AND p.created_at >= :periodStart
                              AND p.created_at < :periodEnd) pa
                     CROSS JOIN LATERAL (
                           SELECT count(*) AS refused
                             FROM pick_up_refusals r
                             JOIN hubs h ON h.id = r.hub_id
                            WHERE h.subfleet_id = s.id
                              AND r.refused_at >= :periodStart
                              AND r.refused_at < :periodEnd) re
                     WHERE s.franchise_id = :franchiseId
                     ORDER BY s.name
                    """)
    List<SubfleetIndicators> findByFranchise(Long franchiseId, Instant periodStart, Instant periodEnd, Instant now);
}
