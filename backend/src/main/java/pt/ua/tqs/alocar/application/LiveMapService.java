package pt.ua.tqs.alocar.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.AlertKind;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterAlert;
import pt.ua.tqs.alocar.domain.ScooterAlertRepository;
import pt.ua.tqs.alocar.domain.ScooterPosition;
import pt.ua.tqs.alocar.domain.ScooterPositionRepository;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.SubfleetRepository;
import pt.ua.tqs.alocar.domain.TelemetryReading;
import pt.ua.tqs.alocar.domain.TelemetryReadingRepository;

/**
 * US12 (BR9): the live map. Every scooter of the franchise, or of one residence for its manager, at its
 * last reported position; and the route of a scooter that may have been stolen. RGPD: a route is only
 * given for a THEFT alert, from its opening until it closed (or until now).
 */
@Service
@Transactional(readOnly = true)
public class LiveMapService {

    private final ScooterRepository scooters;
    private final ScooterPositionRepository positions;
    private final TelemetryReadingRepository readings;
    private final ScooterAlertRepository alerts;
    private final FranchiseRepository franchises;
    private final SubfleetRepository subfleets;
    private final Clock clock;

    public LiveMapService(
            ScooterRepository scooters,
            ScooterPositionRepository positions,
            TelemetryReadingRepository readings,
            ScooterAlertRepository alerts,
            FranchiseRepository franchises,
            SubfleetRepository subfleets,
            Clock clock) {
        this.scooters = scooters;
        this.positions = positions;
        this.readings = readings;
        this.alerts = alerts;
        this.franchises = franchises;
        this.subfleets = subfleets;
        this.clock = clock;
    }

    public List<ScooterOnMap> ofFranchise(Long franchiseId) {
        if (!franchises.existsById(franchiseId)) {
            throw new NotFoundException("Franchise " + franchiseId + " not found");
        }
        return onMap(scooters.findByHubSubfleetFranchiseIdOrderByCodeAsc(franchiseId));
    }

    public List<ScooterOnMap> ofSubfleet(Long subfleetId) {
        if (!subfleets.existsById(subfleetId)) {
            throw new NotFoundException("Subfleet " + subfleetId + " not found");
        }
        return onMap(scooters.findByHubSubfleetIdOrderByCodeAsc(subfleetId));
    }

    /** The readings of the scooter of a THEFT alert since it opened, the oldest first. */
    public List<TelemetryReading> route(Long alertId) {
        ScooterAlert alert = alerts.findWithScooterById(alertId)
                .orElseThrow(() -> new NotFoundException("Alert " + alertId + " not found"));
        if (alert.getKind() != AlertKind.THEFT) {
            throw new BusinessRuleException(
                    AlertService.ALERT_WRONG_KIND, "Só há percurso para um alerta de possível roubo");
        }
        Instant until = alert.isOpen() ? clock.instant() : alert.getClosedAt();
        return readings.findByScooterIdAndRecordedAtBetweenOrderByRecordedAtAsc(
                alert.getScooter().getId(), alert.getOpenedAt(), until);
    }

    private List<ScooterOnMap> onMap(List<Scooter> found) {
        Map<Long, ScooterPosition> last = positions.findByScooterIdIn(found.stream().map(Scooter::getId).toList())
                .stream()
                .collect(Collectors.toMap(ScooterPosition::getScooterId, Function.identity()));
        return found.stream()
                .map(scooter -> new ScooterOnMap(scooter, last.get(scooter.getId())))
                .toList();
    }
}
