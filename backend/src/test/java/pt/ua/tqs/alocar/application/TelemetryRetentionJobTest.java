package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.tqs.alocar.domain.TelemetryReadingRepository;
import pt.ua.tqs.alocar.domain.TelemetryRetention;

/** SCRUM-362: every night the readings older than the retention are deleted. */
@ExtendWith(MockitoExtension.class)
class TelemetryRetentionJobTest {

    @Mock
    private TelemetryReadingRepository readings;

    @Test
    @Requirement("SCRUM-362")
    void deletesTheReadingsRecordedBeforeTheCutoff() {
        Instant now = Instant.parse("2026-11-30T03:00:00Z");
        TelemetryRetentionJob job = new TelemetryRetentionJob(
                readings, new TelemetryRetention(Duration.ofDays(7)), Clock.fixed(now, ZoneId.of("Europe/Lisbon")));
        when(readings.deleteRecordedBefore(Instant.parse("2026-11-23T03:00:00Z"))).thenReturn(42);

        assertThat(job.deleteOldReadings()).isEqualTo(42);
    }
}
