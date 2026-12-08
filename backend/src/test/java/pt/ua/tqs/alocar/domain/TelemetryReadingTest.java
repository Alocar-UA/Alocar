package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** BR9: a reading keeps where the scooter was, how fast it went and when. */
class TelemetryReadingTest {

    private static final Instant RECORDED = Instant.parse("2026-11-23T08:35:00Z");
    private static final Instant RECEIVED = Instant.parse("2026-11-23T08:35:01Z");

    private final Scooter scooter = new Scooter("TR-001", new Hub("Hub Bloco A", "A", 8), ScooterStatus.AVAILABLE);

    @Test
    @Requirement("SCRUM-362")
    void keepsThePositionTheSpeedAndBothTimes() {
        TelemetryReading reading = new TelemetryReading(scooter, RECORDED, 40.6405, -8.6538, 12.5, RECEIVED);

        assertThat(reading.getScooter()).isSameAs(scooter);
        assertThat(reading.getRecordedAt()).isEqualTo(RECORDED);
        assertThat(reading.getLatitude()).isEqualTo(40.6405);
        assertThat(reading.getLongitude()).isEqualTo(-8.6538);
        assertThat(reading.getSpeedKmh()).isEqualTo(12.5);
        assertThat(reading.getReceivedAt()).isEqualTo(RECEIVED);
    }

    @Test
    @Requirement("SCRUM-362")
    void speedIsOptional() {
        assertThat(new TelemetryReading(scooter, RECORDED, 40.6405, -8.6538, null, RECEIVED).getSpeedKmh())
                .isNull();
    }

    @ParameterizedTest
    @CsvSource({"90, 180", "-90, -180", "0, 0"})
    @Requirement("SCRUM-362")
    void positionsAtTheLimitsAreAccepted(double latitude, double longitude) {
        assertThat(new TelemetryReading(scooter, RECORDED, latitude, longitude, 0.0, RECEIVED).getLatitude())
                .isEqualTo(latitude);
    }

    @ParameterizedTest
    @CsvSource({"90.0001, 0", "-90.0001, 0", "0, 180.0001", "0, -180.0001"})
    @Requirement("SCRUM-362")
    void positionsOutsideTheEarthAreRefused(double latitude, double longitude) {
        assertThatThrownBy(() -> new TelemetryReading(scooter, RECORDED, latitude, longitude, 0.0, RECEIVED))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @Requirement("SCRUM-362")
    void negativeSpeedIsRefused() {
        assertThatThrownBy(() -> new TelemetryReading(scooter, RECORDED, 40.6405, -8.6538, -0.1, RECEIVED))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
