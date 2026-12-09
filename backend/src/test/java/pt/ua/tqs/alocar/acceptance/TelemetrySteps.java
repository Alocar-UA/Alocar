package pt.ua.tqs.alocar.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.application.TelemetryService;
import pt.ua.tqs.alocar.domain.ScooterPositionRepository;

/**
 * SCRUM-362: the telemetry of a scooter reaches the backend. The steps call the telemetry service, as
 * the MQTT adapter does (the adapter itself is covered by MqttTelemetryIT). The scooters come from
 * {@link UseSteps} (same scenario); every reading is at the same place, only its time changes.
 */
public class TelemetrySteps {

    private static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");
    private static final double LATITUDE = 40.6405;
    private static final double LONGITUDE = -8.6538;

    @Autowired
    private TelemetryService telemetry;

    @Autowired
    private ScooterPositionRepository positions;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private UseSteps uses;

    private boolean lastFaultOpenedATicket;

    @Quando("a trotinete {string} envia uma leitura às {hora}")
    public void scooterSendsReading(String code, LocalTime time) {
        telemetry.record(codeOf(code), at(time), LATITUDE, LONGITUDE, 0.0);
    }

    @Dado("que a trotinete {string} enviou uma leitura às {hora}")
    public void scooterSentReading(String code, LocalTime time) {
        assertThat(telemetry.record(codeOf(code), at(time), LATITUDE, LONGITUDE, 0.0)).isTrue();
    }

    @Então("a última posição da trotinete {string} é a das {hora}")
    public void lastPositionIsFrom(String code, LocalTime time) {
        assertThat(positions.findById(uses.scooterOf(code).getId()))
                .get()
                .satisfies(position -> assertThat(position.getRecordedAt()).isEqualTo(at(time)));
    }

    @E("a trotinete {string} tem {int} leitura(s) guardada(s)")
    public void scooterHasReadings(String code, int count) {
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM telemetry_readings WHERE scooter_id = ?",
                        Integer.class,
                        uses.scooterOf(code).getId()))
                .isEqualTo(count);
    }

    /** The simulator's FAULT_RAISED event, at the scenario's current time. */
    @Quando("a trotinete {string} deteta a avaria {string}")
    public void scooterDetectsFault(String code, String faultCode) {
        lastFaultOpenedATicket = telemetry.faultRaised(codeOf(code), faultCode, "WARNING", null, clock.instant());
    }

    @Dado("que a trotinete {string} detetou a avaria {string}")
    public void scooterDetectedFault(String code, String faultCode) {
        scooterDetectsFault(code, faultCode);
        assertThat(lastFaultOpenedATicket).isTrue();
    }

    @Então("a trotinete {string} tem {int} ticket(s) aberto(s)")
    public void scooterHasOpenTickets(String code, int count) {
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM maintenance_tickets WHERE scooter_id = ? AND closed_at IS NULL",
                        Integer.class,
                        uses.scooterOf(code).getId()))
                .isEqualTo(count);
    }

    /** The code the scooter has in the database (with the scenario's suffix). */
    private String codeOf(String code) {
        return uses.scooterOf(code).getCode();
    }

    private static Instant at(LocalTime time) {
        return ZonedDateTime.of(2026, 11, 23, time.getHour(), time.getMinute(), 0, 0, LISBON).toInstant();
    }
}
