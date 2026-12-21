package pt.ua.tqs.alocar.adapters.telemetry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import org.eclipse.paho.mqttv5.client.IMqttMessageListener;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttSubscription;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.TestTokens;
import pt.ua.tqs.alocar.TestcontainersConfiguration;

/**
 * SCRUM-362 end to end inside the backend: messages of the telemetry contract published on a real
 * Mosquitto broker (the version the simulator is tested with) reach the database. Uses the seeded
 * scooters TR-001 and TR-002 (fleet "alocar", vehicle id = scooter code). SLO4 (US12) is measured here
 * too, from the message on the broker to the alert in the franchisee's API.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class, TestTokens.class})
class MqttTelemetryIT {

    /**
     * SLO4: an alert is on the franchisee's screen within 15 s of the reading. The screen asks for the
     * alerts every 5 s, so the backend has 10 s from the message on the broker to the alert in the API.
     */
    private static final Duration SLO4_BACKEND_BUDGET = Duration.ofSeconds(10);

    @Container
    static final GenericContainer<?> MOSQUITTO = new GenericContainer<>("eclipse-mosquitto:2.0.22")
            .withCommand("mosquitto", "-c", "/mosquitto-no-auth.conf")
            .withExposedPorts(1883)
            .waitingFor(Wait.forLogMessage(".*mosquitto version .* running.*", 1));

    @DynamicPropertySource
    static void broker(DynamicPropertyRegistry properties) {
        properties.add("alocar.telemetry.mqtt.enabled", () -> "true");
        properties.add("alocar.telemetry.mqtt.url", MqttTelemetryIT::brokerUrl);
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MqttTelemetryListener listener;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TestTokens tokens;

    @Autowired
    private MutableClock clock;

    private MqttClient publisher;
    private long tr001;
    private long tr002;

    @BeforeEach
    void setUp() throws MqttException {
        tr001 = jdbc.queryForObject("SELECT id FROM scooters WHERE code = 'TR-001'", Long.class);
        tr002 = jdbc.queryForObject("SELECT id FROM scooters WHERE code = 'TR-002'", Long.class);
        publisher = new MqttClient(brokerUrl(), "mqtt-telemetry-it", new MemoryPersistence());
        publisher.connect();
        // The backend subscribes when the broker accepts it; messages published before are not for it.
        await().atMost(Duration.ofSeconds(15)).until(listener::isSubscribed);
    }

    @AfterEach
    void cleanUp() throws MqttException {
        publisher.disconnect();
        publisher.close();
        jdbc.update("DELETE FROM payments");
        jdbc.update("DELETE FROM uses");
        jdbc.update("DELETE FROM telemetry_readings WHERE scooter_id IN (?, ?)", tr001, tr002);
        jdbc.update("DELETE FROM scooter_positions WHERE scooter_id IN (?, ?)", tr001, tr002);
        // US12: TR-001 is read away from Hub Bloco A, so a possible theft alert opens.
        jdbc.update("DELETE FROM scooter_alerts WHERE scooter_id IN (?, ?)", tr001, tr002);
        jdbc.update("DELETE FROM maintenance_tickets WHERE scooter_id IN (?, ?)", tr001, tr002);
        jdbc.update("UPDATE scooters SET status = 'AVAILABLE', docked_at = NULL WHERE id IN (?, ?)", tr001, tr002);
    }

    @Test
    @Requirement("SCRUM-100")
    void aReadingPublishedOnTheBrokerIsKeptAndMovesTheScooter() throws MqttException {
        publish("fleet/alocar/vehicles/TR-001/telemetry", """
                {"schemaVersion": "1.0.0", "messageId": "7d9f2c4e-3b1a-4e55-9a60-0c1f8f6b1a01",
                 "type": "telemetry", "timestamp": "2026-11-23T08:35:00Z", "fleetId": "alocar", "vehicleId": "TR-001",
                 "data": {"batteryPercent": 80, "lockState": "locked", "position": {"lat": 40.6405, "lon": -8.6538},
                          "hubId": "hub-01", "faultCode": null, "speedKmh": 12.5}}""");

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM telemetry_readings WHERE scooter_id = ? AND speed_kmh = 12.5",
                        Long.class,
                        tr001))
                .isEqualTo(1L));
        assertThat(jdbc.queryForObject(
                        "SELECT latitude FROM scooter_positions WHERE scooter_id = ?", Double.class, tr001))
                .isEqualTo(40.6405);
    }

    @Test
    @Requirement("SCRUM-101")
    void aFaultRaisedOnTheBrokerOpensATicketAndTakesTheScooterToMaintenance() throws MqttException {
        publish("fleet/alocar/vehicles/TR-002/events", """
                {"schemaVersion": "1.0.0", "messageId": "0b8e5a62-5d6e-4c0a-8d11-2f6c0b9f4a02",
                 "type": "event", "timestamp": "2026-11-23T08:35:00Z", "fleetId": "alocar", "vehicleId": "TR-002",
                 "data": {"eventType": "FAULT_RAISED", "severity": "WARNING", "faultCode": "BRAKE_WEAR",
                          "lockState": null, "description": "Rear brake pad below threshold"}}""");

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                        "SELECT description FROM maintenance_tickets WHERE scooter_id = ? AND closed_at IS NULL",
                        String.class,
                        tr002))
                .isEqualTo("Avaria detetada pela trotinete: BRAKE_WEAR (WARNING): Rear brake pad below threshold"));
        assertThat(jdbc.queryForObject("SELECT status FROM scooters WHERE id = ?", String.class, tr002))
                .isEqualTo("MAINTENANCE");
    }

    @Test
    @Requirement("SCRUM-100")
    void slo4APossibleTheftIsInTheFranchiseesAlertsWithin10SecondsOfTheMessage() throws MqttException {
        long franchise = jdbc.queryForObject(
                "SELECT franchise_id FROM subfleets WHERE name = 'Residencial Quinta das Acácias'", Long.class);
        long published = System.nanoTime();

        publish("fleet/alocar/vehicles/TR-001/telemetry", """
                {"schemaVersion": "1.0.0", "messageId": "5c2e9a71-8f4b-4d36-b0e2-9a7c1d3f5e04",
                 "type": "telemetry", "timestamp": "2026-11-23T08:36:00Z", "fleetId": "alocar", "vehicleId": "TR-001",
                 "data": {"batteryPercent": 78, "lockState": "unlocked", "position": {"lat": 40.6405, "lon": -8.6538},
                          "hubId": null, "faultCode": null, "speedKmh": 14.0}}""");

        await().atMost(SLO4_BACKEND_BUDGET)
                .pollInterval(Duration.ofMillis(100))
                .untilAsserted(() -> assertThat(mvc.get()
                                .uri("/api/v1/franchises/{id}/alerts", franchise)
                                .header(HttpHeaders.AUTHORIZATION, tokens.franchisee()))
                        .bodyJson()
                        .extractingPath("$[?(@.scooterCode == 'TR-001')].kind")
                        .asArray()
                        .containsExactly("THEFT"));
        assertThat(Duration.ofNanos(System.nanoTime() - published)).isLessThanOrEqualTo(SLO4_BACKEND_BUDGET);
    }

    /**
     * US04: the resident takes TR-001 out of Hub Bloco A and locks it there again, without the app. In the
     * garage it has no GPS: the reading that ends the use has no position, only the hub where it is locked.
     */
    @Test
    @Requirement("SCRUM-92")
    void lockingTheScooterBackAtItsHubEndsTheUse() throws Exception {
        clock.setLocal(2026, 11, 23, 8, 35);
        publish("fleet/alocar/vehicles/TR-001/telemetry", """
                {"schemaVersion": "1.0.0", "messageId": "c1f0a6de-2b9d-4a43-8f5e-7d1b2c3e4f04",
                 "type": "telemetry", "timestamp": "2026-11-23T08:34:00Z", "fleetId": "alocar", "vehicleId": "TR-001",
                 "data": {"batteryPercent": 80, "lockState": "locked", "position": {"lat": 40.6310, "lon": -8.6590},
                          "hubId": "hub-bloco-a", "faultCode": null, "speedKmh": 0}}""");
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                        "SELECT docked_at FROM scooters WHERE id = ?", String.class, tr001))
                .isEqualTo("hub-bloco-a"));
        String tiago = tokens.resident(
                jdbc.queryForObject("SELECT email FROM residents WHERE name = 'Tiago Mendes'", String.class));
        MvcTestResult started = mvc.post()
                .uri("/api/v1/uses")
                .header(HttpHeaders.AUTHORIZATION, tiago)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"scooterId\": %d, \"durationMinutes\": 60}".formatted(tr001))
                .exchange();
        assertThat(started).hasStatus(201);
        assertThat(started).bodyJson().extractingPath("$.signalLost").isEqualTo(false);
        assertThat(started).bodyJson().extractingPath("$.lost").isEqualTo(false);
        Number use = JsonPath.read(started.getResponse().getContentAsString(), "$.id");
        clock.setLocal(2026, 11, 23, 9, 0);

        publish("fleet/alocar/vehicles/TR-001/telemetry", """
                {"schemaVersion": "1.0.0", "messageId": "c1f0a6de-2b9d-4a43-8f5e-7d1b2c3e4f05",
                 "type": "telemetry", "timestamp": "2026-11-23T09:00:00Z", "fleetId": "alocar", "vehicleId": "TR-001",
                 "data": {"batteryPercent": 78, "lockState": "unlocked", "position": {"lat": 40.6405, "lon": -8.6538},
                          "hubId": null, "faultCode": null, "speedKmh": 14.0}}""");
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                        "SELECT left_hub FROM uses WHERE id = ?", Boolean.class, use.longValue()))
                .isTrue());

        clock.setLocal(2026, 11, 23, 9, 20);
        publish("fleet/alocar/vehicles/TR-001/telemetry", """
                {"schemaVersion": "1.0.0", "messageId": "c1f0a6de-2b9d-4a43-8f5e-7d1b2c3e4f06",
                 "type": "telemetry", "timestamp": "2026-11-23T09:20:00Z", "fleetId": "alocar", "vehicleId": "TR-001",
                 "data": {"batteryPercent": 74, "lockState": "locked", "position": null,
                          "hubId": "hub-bloco-a", "faultCode": null, "speedKmh": 0}}""");
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> assertThat(readUse(use, tiago))
                .bodyJson()
                .extractingPath("$.endedAt")
                .isEqualTo("2026-11-23T09:20:00Z"));
        assertThat(jdbc.queryForObject("SELECT status FROM scooters WHERE id = ?", String.class, tr001))
                .isEqualTo("AVAILABLE");
    }

    /** US11: the simulator learns on the broker, whenever it starts, which scooters the app has and where. */
    @Test
    @Requirement("SCRUM-99")
    void theFleetIsAnnouncedOnTheBrokerForTheSimulator() throws MqttException {
        BlockingQueue<String> announced = new LinkedBlockingQueue<>();
        publisher.subscribe(
                new MqttSubscription[] {new MqttSubscription("fleet/alocar/vehicles/TR-001/assignment", 1)},
                new IMqttMessageListener[] {(topic, message) -> announced.add(new String(message.getPayload(), StandardCharsets.UTF_8))});

        String message = await().atMost(Duration.ofSeconds(15)).until(announced::poll, Objects::nonNull);

        long hub = jdbc.queryForObject("SELECT hub_id FROM scooters WHERE id = ?", Long.class, tr001);
        assertThat(JsonPath.<String>read(message, "$.data.hubId")).isEqualTo("hub-" + hub);
        assertThat(JsonPath.<Double>read(message, "$.data.position.lat")).isEqualTo(40.6310);
        assertThat(JsonPath.<Boolean>read(message, "$.data.inUse")).isFalse();
    }

    /** US04: how long the backend has been listening, so a use never ends because of its own silence. */
    @Test
    @Requirement("SCRUM-92")
    void theBackendKnowsSinceWhenItReceivesTheTelemetry() {
        assertThat(listener.connectedSince()).hasValueSatisfying(since -> assertThat(since).isNotNull());
    }

    private MvcTestResult readUse(Number use, String authorization) {
        return mvc.get()
                .uri("/api/v1/uses/{id}", use)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .exchange();
    }

    @Test
    void anInvalidMessageIsDroppedAndTheNextOneStillArrives() throws MqttException {
        publish("fleet/alocar/vehicles/TR-001/telemetry", "not json");
        publish("fleet/alocar/vehicles/TR-001/telemetry", """
                {"schemaVersion": "1.0.0", "messageId": "2f6b8d10-9c3e-4b7a-a5d4-6e1f0c2b3a11",
                 "type": "telemetry", "timestamp": "2026-11-23T08:35:05Z", "fleetId": "alocar", "vehicleId": "TR-001",
                 "data": {"batteryPercent": 79, "lockState": "unlocked", "position": {"lat": 40.6412, "lon": -8.6501},
                          "hubId": null, "faultCode": null, "speedKmh": 17.2}}""");

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM telemetry_readings WHERE scooter_id = ?", Long.class, tr001))
                .isEqualTo(1L));
    }

    private void publish(String topic, String payload) throws MqttException {
        publisher.publish(topic, payload.getBytes(StandardCharsets.UTF_8), 1, false);
    }

    private static String brokerUrl() {
        return "tcp://" + MOSQUITTO.getHost() + ":" + MOSQUITTO.getMappedPort(1883);
    }
}
