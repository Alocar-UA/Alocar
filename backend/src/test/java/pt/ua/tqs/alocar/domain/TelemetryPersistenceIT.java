package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.TestcontainersConfiguration;

/**
 * BR9 (SCRUM-362) on a real PostgreSQL: the last position of each scooter only moves forward in time,
 * so a repeated or older reading leaves it where it is.
 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class})
class TelemetryPersistenceIT {

    private static final Instant T0 = Instant.parse("2026-11-23T08:35:00Z");

    @Autowired
    private ScooterPositionRepository positions;

    @Autowired
    private ScooterRepository scooters;

    @Autowired
    private TelemetryReadingRepository readings;

    @Autowired
    private JdbcTemplate jdbc;

    private Scooter tr001;

    @BeforeEach
    void setUp() {
        tr001 = scooters.findByCode("TR-001").orElseThrow();
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM telemetry_readings");
        jdbc.update("DELETE FROM scooter_positions");
    }

    @Test
    @Requirement("SCRUM-100")
    void theFirstReadingPlacesTheScooter() {
        assertThat(positions.moveTo(tr001.getId(), 40.6405, -8.6538, 0.0, T0)).isEqualTo(1);

        ScooterPosition position = positions.findById(tr001.getId()).orElseThrow();
        assertThat(position.getLatitude()).isEqualTo(40.6405);
        assertThat(position.getLongitude()).isEqualTo(-8.6538);
        assertThat(position.getSpeedKmh()).isEqualTo(0.0);
        assertThat(position.getRecordedAt()).isEqualTo(T0);
    }

    @Test
    @Requirement("SCRUM-100")
    void aLaterReadingMovesTheScooter() {
        positions.moveTo(tr001.getId(), 40.6405, -8.6538, 0.0, T0);

        assertThat(positions.moveTo(tr001.getId(), 40.6412, -8.6501, null, T0.plusSeconds(5))).isEqualTo(1);

        ScooterPosition position = positions.findById(tr001.getId()).orElseThrow();
        assertThat(position.getLatitude()).isEqualTo(40.6412);
        assertThat(position.getSpeedKmh()).isNull();
        assertThat(position.getRecordedAt()).isEqualTo(T0.plusSeconds(5));
    }

    @Test
    @Requirement("SCRUM-100")
    void aReadingWithTheSameTimeOrOlderLeavesTheScooterWhereItIs() {
        positions.moveTo(tr001.getId(), 40.6405, -8.6538, 0.0, T0);

        assertThat(positions.moveTo(tr001.getId(), 40.7, -8.7, 30.0, T0)).isZero();
        assertThat(positions.moveTo(tr001.getId(), 40.7, -8.7, 30.0, T0.minusMillis(1))).isZero();

        ScooterPosition position = positions.findById(tr001.getId()).orElseThrow();
        assertThat(position.getLatitude()).isEqualTo(40.6405);
        assertThat(position.getRecordedAt()).isEqualTo(T0);
    }

    @Test
    @Requirement("SCRUM-100")
    void readingsAreKeptWithAnOptionalSpeed() {
        readings.save(new TelemetryReading(tr001, T0, 40.6405, -8.6538, null, T0.plusMillis(300)));

        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM telemetry_readings WHERE scooter_id = ? AND speed_kmh IS NULL",
                        Long.class,
                        tr001.getId()))
                .isEqualTo(1L);
    }

    @Test
    @Requirement("SCRUM-100")
    void readingsRecordedBeforeTheCutoffAreDeletedAndTheOthersKept() {
        Instant cutoff = T0;
        readings.save(new TelemetryReading(tr001, cutoff.minusMillis(1), 40.6405, -8.6538, 0.0, cutoff));
        readings.save(new TelemetryReading(tr001, cutoff, 40.6405, -8.6538, 0.0, cutoff));
        readings.save(new TelemetryReading(tr001, cutoff.plusSeconds(5), 40.6405, -8.6538, 0.0, cutoff));

        assertThat(readings.deleteRecordedBefore(cutoff)).isEqualTo(1);

        assertThat(jdbc.queryForList(
                        "SELECT recorded_at FROM telemetry_readings WHERE scooter_id = ? ORDER BY recorded_at",
                        java.sql.Timestamp.class,
                        tr001.getId()))
                .extracting(java.sql.Timestamp::toInstant)
                .containsExactly(cutoff, cutoff.plusSeconds(5));
    }
}
