package pt.ua.tqs.alocar.application;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import pt.ua.tqs.alocar.domain.TelemetryReadingRepository;
import pt.ua.tqs.alocar.domain.TelemetryRetention;

/**
 * SCRUM-362: every night (alocar.telemetry.retention-cron, city time) deletes the telemetry readings
 * older than the retention (alocar.telemetry.retention). The last position of each scooter stays.
 */
@Component
public class TelemetryRetentionJob {

    private static final Logger LOG = LoggerFactory.getLogger(TelemetryRetentionJob.class);

    private final TelemetryReadingRepository readings;
    private final TelemetryRetention retention;
    private final Clock clock;

    public TelemetryRetentionJob(TelemetryReadingRepository readings, TelemetryRetention retention, Clock clock) {
        this.readings = readings;
        this.retention = retention;
        this.clock = clock;
    }

    /** Returns how many readings were deleted. */
    @Scheduled(cron = "${alocar.telemetry.retention-cron}", zone = "${alocar.time-zone}")
    public int deleteOldReadings() {
        int deleted = readings.deleteRecordedBefore(retention.cutoff(clock.instant()));
        LOG.info("Deleted {} telemetry readings older than {}", deleted, retention.keepFor());
        return deleted;
    }
}
