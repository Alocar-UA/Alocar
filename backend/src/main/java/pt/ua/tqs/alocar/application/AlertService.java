package pt.ua.tqs.alocar.application;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.AlertKind;
import pt.ua.tqs.alocar.domain.AlertPolicy;
import pt.ua.tqs.alocar.domain.AlertStatus;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.GeoPoint;
import pt.ua.tqs.alocar.domain.MaintenanceTicket;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterAlert;
import pt.ua.tqs.alocar.domain.ScooterAlertRepository;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/**
 * US12 (BR10, revised): the alerts raised by the telemetry and what the franchisee does with them.
 *
 * <ul>
 *   <li>A reading above the speed limit opens a SPEEDING alert, whatever the scooter is doing; the
 *       franchisee dismisses it or sends the scooter to maintenance (US13).
 *   <li>An available scooter seen beyond the radius of its hub (only for hubs on the map) may have
 *       been stolen: it becomes POSSIBLE_THEFT and a THEFT alert opens. Back within the radius, the alert
 *       closes by itself and the scooter is available again; the franchisee may also mark it recovered
 *       or lost (retired).
 * </ul>
 *
 * <p>At most one open alert of each kind per scooter. SLO4: alocar.alerts.detection times each alert from
 * its reading to the moment it is open (target: 10 s, so with the screen's 5 s polling it is seen within
 * 15 s).
 */
@Service
@Transactional
public class AlertService {

    public static final String ALERT_CLOSED = "ALERT_CLOSED";
    public static final String ALERT_WRONG_KIND = "ALERT_WRONG_KIND";
    public static final String SCOOTER_HAS_OPEN_TICKET = "SCOOTER_HAS_OPEN_TICKET";
    public static final String SCOOTER_POSSIBLY_STOLEN = "SCOOTER_POSSIBLY_STOLEN";

    /** SLO4: 15 s to the franchisee's screen, which polls every 5 s; the backend has the other 10 s. */
    static final Duration SLO4_BACKEND_BUDGET = Duration.ofSeconds(10);

    private static final Logger LOG = LoggerFactory.getLogger(AlertService.class);

    private final ScooterAlertRepository alerts;
    private final ScooterRepository scooters;
    private final FranchiseRepository franchises;
    private final SubfleetRepository subfleets;
    private final MaintenanceService maintenance;
    private final AlertPolicy policy;
    private final MeterRegistry registry;
    private final Timer detection;
    private final Clock clock;

    public AlertService(
            ScooterAlertRepository alerts,
            ScooterRepository scooters,
            FranchiseRepository franchises,
            SubfleetRepository subfleets,
            MaintenanceService maintenance,
            AlertPolicy policy,
            MeterRegistry registry,
            Clock clock) {
        this.alerts = alerts;
        this.scooters = scooters;
        this.franchises = franchises;
        this.subfleets = subfleets;
        this.maintenance = maintenance;
        this.policy = policy;
        this.registry = registry;
        this.clock = clock;
        this.detection = Timer.builder("alocar.alerts.detection")
                .description("SLO4: time from the reading that raised an alert to the alert being open")
                .publishPercentileHistogram()
                .serviceLevelObjectives(SLO4_BACKEND_BUDGET)
                .register(registry);
    }

    /** BR10: a kept reading of the scooter (the newest one) may open or close its alerts. */
    public void onReading(Scooter scooter, GeoPoint position, Double speedKmh, Instant recordedAt) {
        if (policy.isSpeeding(speedKmh) && openAlert(scooter, AlertKind.SPEEDING).isEmpty()) {
            open(ScooterAlert.speeding(scooter, position, speedKmh, recordedAt), recordedAt);
        }
        Optional<GeoPoint> hub = scooter.getHub().location();
        if (hub.isEmpty()) {
            return;
        }
        boolean away = policy.isAwayFromHub(hub.get().distanceMetersTo(position));
        if (away && scooter.getStatus() == ScooterStatus.AVAILABLE) {
            scooter.flagPossibleTheft();
            // Saved now, so a pick-up that changed the scooter meanwhile wins and this reading is dropped.
            scooters.saveAndFlush(scooter);
            if (openAlert(scooter, AlertKind.THEFT).isEmpty()) {
                open(ScooterAlert.theft(scooter, position, recordedAt), recordedAt);
            }
        } else if (!away && scooter.getStatus() == ScooterStatus.POSSIBLE_THEFT) {
            openAlert(scooter, AlertKind.THEFT).ifPresent(alert -> alert.recover(clock.instant()));
            recover(scooter);
            scooters.saveAndFlush(scooter);
            LOG.info("Scooter {} is back at its hub; possible theft closed", scooter.getCode());
        }
    }

    /** SPEEDING: the franchisee saw it and does nothing more. */
    public ScooterAlert dismiss(Long alertId) {
        ScooterAlert alert = openAlert(alertId, AlertKind.SPEEDING);
        alert.dismiss(clock.instant());
        return alert;
    }

    /**
     * SPEEDING: the franchisee sends the scooter to maintenance (US13): an available scooter goes now, one
     * in use when it is returned. Refused for a scooter that already has an open ticket or that may have
     * been stolen.
     */
    public MaintenanceTicket openTicket(Long alertId) {
        ScooterAlert alert = openAlert(alertId, AlertKind.SPEEDING);
        Scooter scooter = alert.getScooter();
        if (scooter.getStatus() == ScooterStatus.POSSIBLE_THEFT || scooter.getStatus() == ScooterStatus.RETIRED) {
            throw new BusinessRuleException(
                    SCOOTER_POSSIBLY_STOLEN, "A trotinete pode ter sido roubada; trate primeiro o alerta de roubo");
        }
        Instant now = clock.instant();
        String description = String.format(
                Locale.ROOT, "Excesso de velocidade: %.1f km/h", alert.getSpeedKmh());
        MaintenanceTicket ticket = maintenance.openDetectedFault(scooter.getCode(), description, now)
                .orElseThrow(() -> new BusinessRuleException(
                        SCOOTER_HAS_OPEN_TICKET, "A trotinete já tem um ticket de manutenção aberto"));
        alert.ticketOpened(ticket, now);
        return ticket;
    }

    /** THEFT: the franchisee found the scooter; it is available again, or in maintenance (see recover). */
    public ScooterAlert markRecovered(Long alertId) {
        ScooterAlert alert = openAlert(alertId, AlertKind.THEFT);
        alert.recover(clock.instant());
        if (alert.getScooter().getStatus() == ScooterStatus.POSSIBLE_THEFT) {
            recover(alert.getScooter());
        }
        return alert;
    }

    /** THEFT: the franchisee gives the scooter up; it leaves the fleet (retired). */
    public ScooterAlert markLost(Long alertId) {
        ScooterAlert alert = openAlert(alertId, AlertKind.THEFT);
        alert.markLost(clock.instant());
        if (alert.getScooter().getStatus() == ScooterStatus.POSSIBLE_THEFT) {
            alert.getScooter().retire();
        }
        return alert;
    }

    @Transactional(readOnly = true)
    public ScooterAlert alert(Long alertId) {
        return alerts.findWithScooterById(alertId)
                .orElseThrow(() -> new NotFoundException("Alert " + alertId + " not found"));
    }

    /** The alerts of a franchise in that status, the most recent first. */
    @Transactional(readOnly = true)
    public List<ScooterAlert> alertsOfFranchise(Long franchiseId, AlertStatus status) {
        if (!franchises.existsById(franchiseId)) {
            throw new NotFoundException("Franchise " + franchiseId + " not found");
        }
        return alerts.findOfFranchise(franchiseId, status);
    }

    /** The alerts of a residence (subfleet) in that status, the most recent first. */
    @Transactional(readOnly = true)
    public List<ScooterAlert> alertsOfSubfleet(Long subfleetId, AlertStatus status) {
        if (!subfleets.existsById(subfleetId)) {
            throw new NotFoundException("Subfleet " + subfleetId + " not found");
        }
        return alerts.findOfSubfleet(subfleetId, status);
    }

    /**
     * The scooter that may have been stolen is back: available, or in maintenance if it has an open ticket
     * (BR11). It is locked first, so a fault it detects at this moment waits for this.
     */
    private void recover(Scooter scooter) {
        scooters.findByIdForUpdate(scooter.getId());
        boolean faulty = maintenance.hasOpenTicket(scooter.getId());
        scooter.recover();
        if (faulty) {
            scooter.reportFault();
        }
    }

    private Optional<ScooterAlert> openAlert(Scooter scooter, AlertKind kind) {
        return alerts.findByScooterIdAndKindAndStatus(scooter.getId(), kind, AlertStatus.OPEN);
    }

    private ScooterAlert openAlert(Long alertId, AlertKind kind) {
        ScooterAlert alert = alert(alertId);
        if (alert.getKind() != kind) {
            throw new BusinessRuleException(ALERT_WRONG_KIND, "Esta ação não se aplica a este tipo de alerta");
        }
        if (!alert.isOpen()) {
            throw new BusinessRuleException(ALERT_CLOSED, "O alerta já foi tratado");
        }
        return alert;
    }

    private void open(ScooterAlert alert, Instant recordedAt) {
        alerts.save(alert);
        Counter.builder("alocar.alerts.opened")
                .description("Alerts opened from the telemetry, by kind")
                .tag("kind", alert.getKind().name())
                .register(registry)
                .increment();
        Duration late = Duration.between(recordedAt, clock.instant());
        detection.record(late.isNegative() ? Duration.ZERO : late);
        LOG.info("{} alert opened for scooter {}", alert.getKind(), alert.getScooter().getCode());
    }
}
