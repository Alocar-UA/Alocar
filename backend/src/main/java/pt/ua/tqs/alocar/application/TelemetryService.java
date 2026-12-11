package pt.ua.tqs.alocar.application;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.GeoPoint;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterPositionRepository;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.TelemetryReading;
import pt.ua.tqs.alocar.domain.TelemetryReadingRepository;

/**
 * SCRUM-362 (BR9): what the backend does with the telemetry of the scooters. It is the only way in for
 * the telemetry adapter (adapters/telemetry), which knows the MQTT contract; this service does not.
 */
@Service
@Transactional
public class TelemetryService {

    /** SLO3: the p95 of the telemetry delay stays under 5 s (QA Manual, section 5.4). */
    static final Duration SLO3_TARGET = Duration.ofSeconds(5);

    private static final Logger LOG = LoggerFactory.getLogger(TelemetryService.class);

    private final ScooterRepository scooters;
    private final ScooterPositionRepository positions;
    private final TelemetryReadingRepository readings;
    private final MaintenanceService maintenance;
    private final AlertService alerts;
    private final Timer delay;
    private final Clock clock;

    public TelemetryService(
            ScooterRepository scooters,
            ScooterPositionRepository positions,
            TelemetryReadingRepository readings,
            MaintenanceService maintenance,
            AlertService alerts,
            MeterRegistry registry,
            Clock clock) {
        this.scooters = scooters;
        this.positions = positions;
        this.readings = readings;
        this.maintenance = maintenance;
        this.alerts = alerts;
        this.clock = clock;
        this.delay = Timer.builder("alocar.telemetry.delay")
                .description("SLO3: time from a reading's own timestamp until the backend kept it")
                .publishPercentileHistogram()
                .serviceLevelObjectives(SLO3_TARGET)
                .register(registry);
    }

    /**
     * BR9: keeps a reading of a scooter and moves it to that position. A reading of a scooter the
     * network does not know, or one not newer than the scooter's last reading (repeated delivery or an
     * old retained message), is ignored. A kept reading may open or close an alert (US12, BR10), and its
     * delay counts for SLO3 (alocar.telemetry.delay). Returns whether the reading was kept.
     */
    public boolean record(String scooterCode, Instant recordedAt, double latitude, double longitude, Double speedKmh) {
        Optional<Scooter> found = scooters.findByCode(scooterCode);
        if (found.isEmpty()) {
            LOG.debug("Telemetry of unknown scooter {} ignored", scooterCode);
            return false;
        }
        Scooter scooter = found.get();
        TelemetryReading reading =
                new TelemetryReading(scooter, recordedAt, latitude, longitude, speedKmh, clock.instant());
        if (positions.moveTo(scooter.getId(), latitude, longitude, speedKmh, recordedAt) == 0) {
            LOG.debug("Telemetry of {} at {} is not newer than the last one; ignored", scooterCode, recordedAt);
            return false;
        }
        readings.save(reading);
        // SLO3: a scooter whose clock runs ahead would give a negative delay; it counts as none.
        Duration late = Duration.between(recordedAt, reading.getReceivedAt());
        delay.record(late.isNegative() ? Duration.ZERO : late);
        alerts.onReading(scooter, new GeoPoint(latitude, longitude), speedKmh, recordedAt);
        return true;
    }

    /**
     * BR11: the scooter detected a fault (telemetry event FAULT_RAISED), so a maintenance ticket is
     * opened with the fault's code, severity and description, whatever the severity. Returns whether a
     * ticket was opened (see {@link MaintenanceService#openDetectedFault}).
     */
    public boolean faultRaised(
            String scooterCode, String faultCode, String severity, String description, Instant detectedAt) {
        String text = "Avaria detetada pela trotinete: " + faultCode + " (" + severity + ")";
        if (description != null && !description.isBlank()) {
            text += ": " + description.strip();
        }
        return maintenance.openDetectedFault(scooterCode, text, detectedAt).isPresent();
    }
}
