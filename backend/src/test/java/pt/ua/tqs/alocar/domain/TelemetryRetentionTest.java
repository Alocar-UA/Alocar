package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** SCRUM-362: telemetry readings are kept for a limited time (RGPD), 7 days by default. */
class TelemetryRetentionTest {

    @Test
    @Requirement("SCRUM-362")
    void readingsOlderThanTheRetentionAreTheOnesToDelete() {
        TelemetryRetention retention = new TelemetryRetention(Duration.ofDays(7));

        assertThat(retention.cutoff(Instant.parse("2026-11-30T03:00:00Z")))
                .isEqualTo(Instant.parse("2026-11-23T03:00:00Z"));
    }

    @Test
    @Requirement("SCRUM-362")
    void retentionMustBePositive() {
        assertThatThrownBy(() -> new TelemetryRetention(Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TelemetryRetention(Duration.ofDays(-1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TelemetryRetention(null)).isInstanceOf(NullPointerException.class);
    }
}
