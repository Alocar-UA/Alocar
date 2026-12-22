package pt.ua.tqs.alocar.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.application.port.PaymentGateway;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.LateReturnPolicy;
import pt.ua.tqs.alocar.domain.MaintenanceTicketRepository;
import pt.ua.tqs.alocar.domain.Payment;
import pt.ua.tqs.alocar.domain.PaymentKind;
import pt.ua.tqs.alocar.domain.PaymentRepository;
import pt.ua.tqs.alocar.domain.PaymentStatus;
import pt.ua.tqs.alocar.domain.PickUpRefusal;
import pt.ua.tqs.alocar.domain.PickUpRefusalRepository;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Tariff;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

/** Use cases UC2 (start a use), UC3 (return the scooter) and UC4 (history of uses and payments). */
@Service
@Transactional
public class UseService {

    public static final String USE_NOT_LOST_YET = "USE_NOT_LOST_YET";
    public static final String NO_LOSS_FINE = "NO_LOSS_FINE";
    public static final String LOSS_WAIVER_EXPIRED = "LOSS_WAIVER_EXPIRED";
    public static final String REFUND_DECLINED = "REFUND_DECLINED";
    public static final String SCOOTER_NOT_WAITING = "SCOOTER_NOT_WAITING";

    private static final Logger LOG = LoggerFactory.getLogger(UseService.class);

    private final UseRepository useRepository;
    private final ScooterRepository scooterRepository;
    private final HubRepository hubRepository;
    private final ResidentRepository residentRepository;
    private final PaymentRepository paymentRepository;
    private final PickUpRefusalRepository refusalRepository;
    private final MaintenanceTicketRepository tickets;
    private final PaymentGateway paymentGateway;
    private final Tariff networkTariff;
    private final LateReturnPolicy lateReturns;
    private final Clock clock;

    public UseService(
            UseRepository useRepository,
            ScooterRepository scooterRepository,
            HubRepository hubRepository,
            ResidentRepository residentRepository,
            PaymentRepository paymentRepository,
            PickUpRefusalRepository refusalRepository,
            MaintenanceTicketRepository tickets,
            PaymentGateway paymentGateway,
            Tariff networkTariff,
            LateReturnPolicy lateReturns,
            Clock clock) {
        this.useRepository = useRepository;
        this.scooterRepository = scooterRepository;
        this.hubRepository = hubRepository;
        this.residentRepository = residentRepository;
        this.paymentRepository = paymentRepository;
        this.refusalRepository = refusalRepository;
        this.tickets = tickets;
        this.paymentGateway = paymentGateway;
        this.networkTariff = networkTariff;
        this.lateReturns = lateReturns;
        this.clock = clock;
    }

    /**
     * UC2 / US03: the resident picks a free scooter at a hub of their subfleet and pays the chosen time.
     *
     * <p>US15: a scooter that is no longer available is recorded as a pick-up refused for lack of
     * scooters, and that refusal must stay although the request fails, so that exception does not roll
     * back. Everything before the availability check only reads.
     *
     * <p>SCRUM-1150: the resident and the scooter are locked first, always in this order. Of two pick-ups
     * at once, the second waits and then sees the use the first one started, so it is refused (BR3 or BR6)
     * before it pays, instead of failing on the unique indexes of the active uses.
     */
    @Transactional(noRollbackFor = ScooterNotAvailableException.class)
    public Use start(Long residentId, Long scooterId, int durationMinutes) {
        Resident resident = residentRepository
                .findByIdForUpdate(residentId)
                .orElseThrow(() -> new NotFoundException("Resident " + residentId + " not found"));
        Scooter scooter = scooterRepository
                .findByIdForUpdate(scooterId)
                .orElseThrow(() -> new NotFoundException("Scooter " + scooterId + " not found"));
        Hub hub = scooter.getHub();
        Tariff tariff = hub.getSubfleet().getFranchise().tariff(networkTariff);

        if (!tariff.allowsDuration(durationMinutes)) {
            throw new BusinessRuleException(
                    "BR4",
                    "A duração tem de estar entre " + tariff.minDurationMinutes() + " e "
                            + tariff.maxDurationMinutes() + " minutos");
        }
        if (!Objects.equals(hub.getSubfleet().getId(), resident.getSubfleet().getId())) {
            throw new BusinessRuleException("BR2", "A trotinete não pertence à subfrota do residente");
        }
        // Before the scooter: a resident asking twice for the same one already has it, so that is not a
        // refusal for lack of scooters (US15).
        if (useRepository.existsByResidentIdAndEndedAtIsNull(residentId)) {
            throw new BusinessRuleException("BR6", "O residente já tem uma utilização ativa");
        }
        if (!scooter.isAvailable()) {
            refusalRepository.save(new PickUpRefusal(hub, clock.instant()));
            throw new ScooterNotAvailableException();
        }
        LocalDateTime start = LocalDateTime.now(clock);
        if (!hub.isOpenAt(start)) {
            throw new BusinessRuleException("BR3", "O hub está fechado");
        }
        if (!hub.coversPeriod(start, start.plusMinutes(durationMinutes))) {
            throw new BusinessRuleException("BR5", "A utilização tem de terminar antes de o hub fechar");
        }

        long price = tariff.priceFor(durationMinutes);
        if (!paymentGateway.charge(residentId, price, "Utilização da trotinete " + scooter.getCode())) {
            throw new PaymentDeclinedException("Pagamento recusado");
        }
        scooter.pickUp();
        Use use = useRepository.save(new Use(
                resident, scooter, clock.instant(), durationMinutes, price, tariff.finePerLateMinuteCents()));
        if (price > 0) {
            paymentRepository.save(new Payment(use, PaymentKind.USE, price, PaymentStatus.PAID, use.getStartedAt()));
        }
        LOG.atInfo()
                .addKeyValue("useId", use.getId())
                .addKeyValue("residentId", residentId)
                .addKeyValue("scooterId", scooterId)
                .addKeyValue("hubId", hub.getId())
                .log("Use started");
        return use;
    }

    /**
     * UC3 / US04: ends the use of a scooter that never left its hub. From the unlock on, only locking the
     * scooter there again ends it ({@link DockingService}).
     */
    public Use returnScooter(Long useId, Long hubId) {
        Use use = useRepository
                .findByIdForUpdate(useId)
                .orElseThrow(() -> new NotFoundException("Use " + useId + " not found"));
        if (!use.isActive()) {
            throw new BusinessRuleException("USE_ENDED", "A utilização já terminou");
        }
        if (!Objects.equals(use.getHub().getId(), hubId)) {
            throw new BusinessRuleException("BR7", "A trotinete tem de ser devolvida no hub onde foi levantada");
        }
        Instant now = clock.instant();
        if (use.hasLeftHub()) {
            throw new BusinessRuleException(
                    "BR7", "A trotinete ainda não está trancada no hub onde foi levantada; tranque-a lá para terminar");
        }
        return finish(use, now);
    }

    /**
     * US04: the scooter was locked at its pick-up hub at that moment ({@link DockingService}), which ends
     * the use. The delay counts until then, even if the message arrived later (BR8).
     */
    public Use endByLock(Use use, Instant lockedAt) {
        return finish(use, lockedAt);
    }

    /**
     * US04: the scooter stopped sending its signal ({@link LostSignalJob}), which ends the use. The delay
     * counts until its last reading: after that nobody knows whether it was already back (BR8).
     */
    public Use endBySignalLoss(Use use) {
        use.signalWasLost();
        return finish(use, use.getLastSignalAt());
    }

    private Use finish(Use use, Instant now) {
        // BR13 is not built: the PO decided on 13/12/2026 to keep it only as an idea (Product Specs §1.2,
        // docs/po-decisions.md, answer 5). If it is ever built: when a fault was reported during this use
        // (open ticket on the scooter), the late fine is not charged now and the use's payment is kept
        // pending until the technician closes the ticket (MaintenanceService.close): refund and no fine if
        // the fault is real; charge kept plus a fixed fine if there was no fault. It needs a pending
        // payment state. Only the scooter going to MAINTENANCE below is built (SCRUM-362).
        Duration delay = use.delayAt(now);
        // Added by Pedro for US12 (BR8, decided by the PO on 13/12/2026, for every late return): the late fine stops
        // growing at alocar.pricing.max-late-fine-cents (50 €), because a scooter not returned for 48 h
        // would otherwise owe 576 €.
        long fine = lateFine(use, delay);
        // TODO(US04, SCRUM-92): added by Pedro for SCRUM-362. A scooter can now get a maintenance ticket
        // during a use, when it detects a fault itself (telemetry FAULT_RAISED). With an open ticket it
        // goes to MAINTENANCE instead of AVAILABLE when returned, so nobody picks it up before the
        // technician closes the ticket (BR11). The fine and the charge do not change.
        // Locked before looking for the ticket: a fault detected while the fine is being paid waits for the
        // return, and then sends the scooter to maintenance itself.
        Long scooterId = use.getScooter().getId();
        Scooter scooter = scooterRepository
                .findByIdForUpdate(scooterId)
                .orElseThrow(() -> new NotFoundException("Scooter " + scooterId + " not found"));
        if (tickets.existsByScooterIdAndClosedAtIsNull(scooter.getId())) {
            scooter.giveBackForRepair();
        } else {
            scooter.giveBack();
        }
        use.end(now, fine);
        if (fine > 0) {
            chargeFine(use, fine, now);
        }
        LOG.atInfo()
                .addKeyValue("useId", use.getId())
                .addKeyValue("residentId", use.getResident().getId())
                .addKeyValue("hubId", use.getHub().getId())
                .addKeyValue("fineCents", fine)
                .log("Scooter returned");
        return use;
    }

    /**
     * US12: the resident did not return the scooter. From alocar.pricing.lost-after past the expected end
     * the franchisee declares it lost: the use ends now, the late fine until now (BR8, capped) and the
     * loss fine are charged, and the scooter leaves the fleet.
     */
    public Use declareLost(Long useId) {
        Use use = useRepository
                .findByIdForUpdate(useId)
                .orElseThrow(() -> new NotFoundException("Use " + useId + " not found"));
        if (!use.isActive()) {
            throw new BusinessRuleException("USE_ENDED", "A utilização já terminou");
        }
        Instant now = clock.instant();
        Duration delay = use.delayAt(now);
        if (!lateReturns.mayDeclareLost(delay)) {
            throw new BusinessRuleException(
                    USE_NOT_LOST_YET, "A trotinete só pode ser dada como perdida depois de "
                            + lateReturns.lostAfter().toHours() + " horas de atraso");
        }
        long fine = lateFine(use, delay);
        use.getScooter().declareLost();
        use.declareLost(now, fine);
        if (fine > 0) {
            chargeFine(use, fine, now);
        }
        if (lateReturns.lossFineCents() > 0) {
            charge(use, PaymentKind.LOSS, lateReturns.lossFineCents(), "Coima por perda da trotinete ", now);
        }
        LOG.atInfo()
                .addKeyValue("useId", use.getId())
                .addKeyValue("residentId", use.getResident().getId())
                .addKeyValue("fineCents", fine)
                .addKeyValue("lossFineCents", lateReturns.lossFineCents())
                .log("Scooter declared lost");
        return use;
    }

    /**
     * US12: the lost scooter came back intact within alocar.pricing.loss-waiver-window of being declared
     * lost, and the franchisee waives the loss fine: a paid one is refunded, one the resident still owes
     * (declined) is cancelled. The scooter is back in the fleet if its hub has room (US11); otherwise it stays
     * retired until there is one (SCRUM-1019), so the resident never loses the waiver over the hub's places.
     */
    public Use waiveLossFine(Long useId) {
        Use use = useRepository
                .findByIdForUpdate(useId)
                .orElseThrow(() -> new NotFoundException("Use " + useId + " not found"));
        Payment loss = use.isLost()
                ? paymentRepository.findByUseIdAndKind(useId, PaymentKind.LOSS)
                        .filter(p -> p.getStatus() == PaymentStatus.PAID || p.getStatus() == PaymentStatus.DECLINED)
                        .orElse(null)
                : null;
        if (loss == null) {
            throw new BusinessRuleException(NO_LOSS_FINE, "Esta utilização não tem uma coima por perda a perdoar");
        }
        if (!lateReturns.mayWaiveLossFine(use.getLostAt(), clock.instant())) {
            throw new BusinessRuleException(
                    LOSS_WAIVER_EXPIRED, "Já passou o prazo para perdoar a coima por perda");
        }
        if (loss.getStatus() == PaymentStatus.DECLINED) {
            loss.waive();
        } else if (paymentGateway.refund(
                use.getResident().getId(),
                loss.getAmountCents(),
                "Devolução da coima por perda da trotinete " + use.getScooter().getCode())) {
            loss.refund();
        } else {
            throw new BusinessRuleException(REFUND_DECLINED, "O serviço de pagamentos recusou a devolução");
        }
        if (hasRoomAt(use.getScooter().getHub())) {
            putBack(use.getScooter());
        }
        LOG.atInfo()
                .addKeyValue("useId", use.getId())
                .addKeyValue("scooterStatus", use.getScooter().getStatus())
                .log("Loss fine waived");
        return use;
    }

    /**
     * SCRUM-1019: puts back at its hub a lost scooter whose loss fine was waived but that found no place
     * then. Refused while the hub is still full (US11).
     */
    public Use returnLostScooter(Long useId) {
        Use use = useRepository
                .findByIdForUpdate(useId)
                .orElseThrow(() -> new NotFoundException("Use " + useId + " not found"));
        boolean waived = use.isLost()
                && paymentRepository.findByUseIdAndKind(useId, PaymentKind.LOSS)
                        .filter(p -> p.getStatus() == PaymentStatus.REFUNDED || p.getStatus() == PaymentStatus.WAIVED)
                        .isPresent();
        if (!waived || use.getScooter().getStatus() != ScooterStatus.RETIRED) {
            throw new BusinessRuleException(SCOOTER_NOT_WAITING, "Esta trotinete não está à espera de voltar ao hub");
        }
        if (!hasRoomAt(use.getScooter().getHub())) {
            throw new BusinessRuleException(
                    FleetService.HUB_FULL, "O hub está cheio: transfira uma trotinete antes de pôr esta de volta");
        }
        putBack(use.getScooter());
        LOG.atInfo().addKeyValue("useId", use.getId()).log("Lost scooter back at its hub");
        return use;
    }

    @Transactional(readOnly = true)
    public Use get(Long useId) {
        return useRepository.findById(useId).orElseThrow(() -> new NotFoundException("Use " + useId + " not found"));
    }

    /** UC4 / US06: current and previous uses, most recent first. */
    @Transactional(readOnly = true)
    public List<Use> history(Long residentId) {
        requireResident(residentId);
        return useRepository.findByResidentIdOrderByStartedAtDesc(residentId);
    }

    /** UC4 / US06: the resident's payments (durations and fines), most recent first. */
    @Transactional(readOnly = true)
    public List<Payment> payments(Long residentId) {
        requireResident(residentId);
        return paymentRepository.findByResidentIdOrderByCreatedAtDescIdDesc(residentId);
    }

    /**
     * BR8: the fine is charged when the scooter is back. If it is declined, or the payment service
     * fails, the return still goes through and the fine is recorded as owed.
     */
    private long lateFine(Use use, Duration delay) {
        return lateReturns.capLateFine(use.fineTariff(networkTariff).fineFor(delay));
    }

    private void chargeFine(Use use, long fine, Instant now) {
        charge(use, PaymentKind.FINE, fine, "Coima da trotinete ", now);
    }

    /** Charges a fine; a declined or failed charge is recorded as owed (DECLINED) and the use still ends. */
    private void charge(Use use, PaymentKind kind, long amount, String what, Instant now) {
        boolean paid;
        try {
            paid = paymentGateway.charge(use.getResident().getId(), amount, what + use.getScooter().getCode());
        } catch (RuntimeException e) {
            LOG.warn("{} of use {} not charged, payment service failed: {}", kind, use.getId(), e.getMessage());
            paid = false;
        }
        paymentRepository.save(
                new Payment(use, kind, amount, paid ? PaymentStatus.PAID : PaymentStatus.DECLINED, now));
    }

    /**
     * US12: the lost scooter is at its hub again: available, or in maintenance if it has an open ticket
     * (BR11). It is locked first, so a fault it detects at this moment waits for this.
     */
    private void putBack(Scooter scooter) {
        scooterRepository.findByIdForUpdate(scooter.getId());
        boolean faulty = tickets.existsByScooterIdAndClosedAtIsNull(scooter.getId());
        scooter.returnFound();
        if (faulty) {
            scooter.reportFault();
        }
    }

    /**
     * US11: whether the hub has a place for one more scooter. The hub is locked, as when the franchisee
     * registers or transfers a scooter, so two of them cannot take its last place; a retired scooter takes
     * none.
     */
    private boolean hasRoomAt(Hub hub) {
        Hub locked = hubRepository
                .findByIdForUpdate(hub.getId())
                .orElseThrow(() -> new NotFoundException("Hub " + hub.getId() + " not found"));
        return locked.hasRoomFor(scooterRepository.countByHubIdAndStatusNot(hub.getId(), ScooterStatus.RETIRED));
    }

    private void requireResident(Long residentId) {
        if (!residentRepository.existsById(residentId)) {
            throw new NotFoundException("Resident " + residentId + " not found");
        }
    }
}
