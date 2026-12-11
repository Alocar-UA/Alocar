package pt.ua.tqs.alocar.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.LateReturnPolicy;
import pt.ua.tqs.alocar.domain.PaymentKind;
import pt.ua.tqs.alocar.domain.PaymentRepository;
import pt.ua.tqs.alocar.domain.PaymentStatus;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.SubfleetRepository;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

/**
 * US12 (decided with Pedro): the scooters residents did not return, shown with the alerts. A use
 * appears once it is alocar.pricing.lost-after late («Não devolvida»: the franchisee may declare it
 * lost) and, once lost, while its loss fine may still be waived (alocar.pricing.loss-waiver-window):
 * paid (it is refunded) or still owed because the charge was declined (the debt is cancelled). SCRUM-1019:
 * once waived, it stays while its scooter waits for a place at its hub.
 */
@Service
@Transactional(readOnly = true)
public class OverdueUseService {

    /** A loss fine in these states may still be waived. */
    private static final List<PaymentStatus> WAIVABLE = List.of(PaymentStatus.PAID, PaymentStatus.DECLINED);

    /** A loss fine in these states was waived (SCRUM-1019: the scooter may still wait for a place). */
    private static final List<PaymentStatus> WAIVED = List.of(PaymentStatus.REFUNDED, PaymentStatus.WAIVED);

    private final UseRepository uses;
    private final PaymentRepository payments;
    private final FranchiseRepository franchises;
    private final SubfleetRepository subfleets;
    private final LateReturnPolicy policy;
    private final Clock clock;

    public OverdueUseService(
            UseRepository uses,
            PaymentRepository payments,
            FranchiseRepository franchises,
            SubfleetRepository subfleets,
            LateReturnPolicy policy,
            Clock clock) {
        this.uses = uses;
        this.payments = payments;
        this.franchises = franchises;
        this.subfleets = subfleets;
        this.policy = policy;
        this.clock = clock;
    }

    public List<OverdueUse> ofFranchise(Long franchiseId) {
        if (!franchises.existsById(franchiseId)) {
            throw new NotFoundException("Franchise " + franchiseId + " not found");
        }
        Instant now = clock.instant();
        return overdue(
                now,
                uses.findNotReturnedOfFranchise(franchiseId, now.minus(policy.lostAfter())),
                uses.findLostOfFranchise(
                        franchiseId, now.minus(policy.waiverWindow()), PaymentKind.LOSS, WAIVABLE),
                uses.findWaitingForAPlaceOfFranchise(franchiseId, PaymentKind.LOSS, WAIVED, ScooterStatus.RETIRED));
    }

    public List<OverdueUse> ofSubfleet(Long subfleetId) {
        if (!subfleets.existsById(subfleetId)) {
            throw new NotFoundException("Subfleet " + subfleetId + " not found");
        }
        Instant now = clock.instant();
        return overdue(
                now,
                uses.findNotReturnedOfSubfleet(subfleetId, now.minus(policy.lostAfter())),
                uses.findLostOfSubfleet(
                        subfleetId, now.minus(policy.waiverWindow()), PaymentKind.LOSS, WAIVABLE),
                uses.findWaitingForAPlaceOfSubfleet(subfleetId, PaymentKind.LOSS, WAIVED, ScooterStatus.RETIRED));
    }

    /** A use declared lost, as the alert list shows it, right after the franchisee acted on it. */
    public OverdueUse lost(Long useId) {
        Use use = uses.findWithResidentById(useId)
                .orElseThrow(() -> new NotFoundException("Use " + useId + " not found"));
        boolean waived = payments.findByUseIdAndKind(useId, PaymentKind.LOSS)
                .filter(loss -> WAIVED.contains(loss.getStatus()))
                .isPresent();
        return waived ? waitingForAPlace(use) : declaredLost(use);
    }

    private List<OverdueUse> overdue(Instant now, List<Use> notReturned, List<Use> lost, List<Use> waiting) {
        return Stream.of(
                        notReturned.stream().map(use -> new OverdueUse(use, use.delayAt(now).toMinutes(), null, false)),
                        lost.stream().map(this::declaredLost),
                        waiting.stream().map(this::waitingForAPlace))
                .flatMap(Function.identity())
                .toList();
    }

    private OverdueUse declaredLost(Use use) {
        return new OverdueUse(
                use, use.delayAt(use.getLostAt()).toMinutes(), use.getLostAt().plus(policy.waiverWindow()), false);
    }

    /** SCRUM-1019: the loss fine was waived; nothing is left to waive, the scooter may wait for a place. */
    private OverdueUse waitingForAPlace(Use use) {
        return new OverdueUse(use, use.delayAt(use.getLostAt()).toMinutes(), null, true);
    }
}
