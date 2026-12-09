package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.TestcontainersConfiguration;

/**
 * US12 (BR10) on a real PostgreSQL (V17): the alerts of the scooters, at most one open alert of each
 * kind per scooter, found by franchise and by residence; and the seeded hubs placed on the map.
 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class})
class AlertPersistenceIT {

    private static final Instant T0 = Instant.parse("2026-12-08T10:00:00Z");
    private static final GeoPoint AWAY = new GeoPoint(40.6443, -8.6455);

    @Autowired
    private ScooterAlertRepository alerts;

    @Autowired
    private ScooterRepository scooters;

    @Autowired
    private HubRepository hubs;

    @Autowired
    private JdbcTemplate jdbc;

    private Scooter tr006;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM scooter_alerts");
        tr006 = scooters.findByCode("TR-006").orElseThrow();
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM scooter_alerts");
    }

    @Test
    @Requirement("SCRUM-100")
    void anAlertIsKeptWithWhereAndHowFast() {
        ScooterAlert saved = alerts.saveAndFlush(ScooterAlert.speeding(tr006, AWAY, 61.5, T0));

        ScooterAlert read = alerts.findWithScooterById(saved.getId()).orElseThrow();
        assertThat(read.getKind()).isEqualTo(AlertKind.SPEEDING);
        assertThat(read.getStatus()).isEqualTo(AlertStatus.OPEN);
        assertThat(read.getPosition()).isEqualTo(AWAY);
        assertThat(read.getSpeedKmh()).isEqualTo(61.5);
        assertThat(read.getOpenedAt()).isEqualTo(T0);
        assertThat(read.getScooter().getCode()).isEqualTo("TR-006");
        assertThat(read.getScooter().getHub().getName()).isEqualTo("Hub Garagem Central");
    }

    @Test
    @Requirement("SCRUM-100")
    void aScooterHasAtMostOneOpenAlertOfEachKind() {
        ScooterAlert first = alerts.saveAndFlush(ScooterAlert.speeding(tr006, AWAY, 61.5, T0));
        alerts.saveAndFlush(ScooterAlert.theft(tr006, AWAY, T0));

        assertThatThrownBy(() -> alerts.saveAndFlush(ScooterAlert.speeding(tr006, AWAY, 62.0, T0.plusSeconds(5))))
                .isInstanceOf(DataIntegrityViolationException.class);

        first.dismiss(T0.plusSeconds(60));
        alerts.saveAndFlush(first);
        alerts.saveAndFlush(ScooterAlert.speeding(tr006, AWAY, 62.0, T0.plusSeconds(120)));
        assertThat(alerts.findByScooterIdAndKindAndStatus(tr006.getId(), AlertKind.SPEEDING, AlertStatus.OPEN))
                .get()
                .extracting(ScooterAlert::getSpeedKmh)
                .isEqualTo(62.0);
    }

    @Test
    @Requirement("SCRUM-100")
    void alertsAreFoundByFranchiseAndByResidenceTheMostRecentFirst() {
        Scooter tr001 = scooters.findByCode("TR-001").orElseThrow();
        ScooterAlert older = alerts.saveAndFlush(ScooterAlert.theft(tr001, AWAY, T0));
        ScooterAlert newer = alerts.saveAndFlush(ScooterAlert.speeding(tr006, AWAY, 61.5, T0.plusSeconds(5)));
        long valeDaRia = id("SELECT id FROM franchises WHERE city = 'Vale da Ria'");
        long portoSereno = id("SELECT id FROM franchises WHERE city = 'Porto Sereno'");
        long acacias = id("SELECT min(id) FROM subfleets WHERE name = 'Residencial Quinta das Acácias'");
        long jardim = id("SELECT min(id) FROM subfleets WHERE name = 'Condomínio Jardim do Rio'");

        assertThat(ids(alerts.findOfFranchise(valeDaRia, AlertStatus.OPEN))).containsExactly(newer.getId(), older.getId());
        assertThat(ids(alerts.findOfSubfleet(acacias, AlertStatus.OPEN))).containsExactly(newer.getId(), older.getId());
        assertThat(alerts.findOfFranchise(portoSereno, AlertStatus.OPEN)).isEmpty();
        assertThat(alerts.findOfSubfleet(jardim, AlertStatus.OPEN)).isEmpty();
        assertThat(alerts.findOfFranchise(valeDaRia, AlertStatus.DISMISSED)).isEmpty();
    }

    @Test
    @Requirement("SCRUM-100")
    void theSeededHubsArePlacedWhereTheSimulatorPutsThem() {
        assertThat(hubs.findById(hubOf("TR-006")).orElseThrow().location()).contains(new GeoPoint(40.6304, -8.6576));
        assertThat(hubs.findById(hubOf("TR-001")).orElseThrow().location()).contains(new GeoPoint(40.6310, -8.6590));
        assertThat(hubs.findById(hubOf("TR-004")).orElseThrow().location()).contains(new GeoPoint(40.6318, -8.6578));
    }

    @Test
    @Requirement("SCRUM-100")
    void aHubHasBothCoordinatesOrNeither() {
        long hub = hubOf("TR-006");

        assertThatThrownBy(() -> jdbc.update("UPDATE hubs SET latitude = NULL WHERE id = ?", hub))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static List<Long> ids(List<ScooterAlert> found) {
        return found.stream().map(ScooterAlert::getId).toList();
    }

    private long hubOf(String scooterCode) {
        return id("SELECT hub_id FROM scooters WHERE code = '%s'".formatted(scooterCode));
    }

    private long id(String sql) {
        Long id = jdbc.queryForObject(sql, Long.class);
        assertThat(id).isNotNull();
        return id;
    }
}
