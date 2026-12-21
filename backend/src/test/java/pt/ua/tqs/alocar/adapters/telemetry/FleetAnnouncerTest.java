package pt.ua.tqs.alocar.adapters.telemetry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.application.FleetService;
import pt.ua.tqs.alocar.domain.GeoPoint;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterStatus;

/** SCRUM-362: the backend tells the simulated fleet which scooters exist, at which hub, and which are in use. */
@ExtendWith(MockitoExtension.class)
class FleetAnnouncerTest {

    private static final Instant NOW = Instant.parse("2026-11-23T08:35:00Z");
    private static final String TR_007 = "fleet/alocar/vehicles/TR-007/assignment";

    @Mock
    private FleetService fleet;

    private final FakeBroker broker = new FakeBroker();
    private final Hub acacias = hub(12L, new GeoPoint(40.6310, -8.6590));

    private FleetAnnouncer announcer;

    @BeforeEach
    void setUp() {
        announcer = new FleetAnnouncer(fleet, broker, "alocar", Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @Requirement("SCRUM-99")
    void aScooterAddedInTheAppIsAnnouncedAtItsHub() {
        fleetIs(scooter("TR-007", acacias, ScooterStatus.AVAILABLE));

        announcer.announce();

        String message = broker.sent.get(TR_007);
        assertThat(JsonPath.<String>read(message, "$.type")).isEqualTo("assignment");
        assertThat(JsonPath.<String>read(message, "$.fleetId")).isEqualTo("alocar");
        assertThat(JsonPath.<String>read(message, "$.vehicleId")).isEqualTo("TR-007");
        assertThat(JsonPath.<String>read(message, "$.timestamp")).isEqualTo("2026-11-23T08:35:00Z");
        assertThat(JsonPath.<String>read(message, "$.data.hubId")).isEqualTo("hub-12");
        assertThat(JsonPath.<Double>read(message, "$.data.position.lat")).isEqualTo(40.6310);
        assertThat(JsonPath.<Double>read(message, "$.data.position.lon")).isEqualTo(-8.6590);
        assertThat(JsonPath.<Boolean>read(message, "$.data.inUse")).isFalse();
    }

    @Test
    @Requirement("SCRUM-99")
    void aHubThatIsNotOnTheMapHasNoPosition() {
        fleetIs(scooter("TR-007", hub(12L, null), ScooterStatus.AVAILABLE));

        announcer.announce();

        assertThat(JsonPath.<Object>read(broker.sent.get(TR_007), "$.data.position")).isNull();
    }

    /** Only the changes: this runs every second. */
    @Test
    @Requirement("SCRUM-92")
    void aScooterIsAnnouncedAgainOnlyWhenItsUseOrItsHubChanges() {
        fleetIs(scooter("TR-007", acacias, ScooterStatus.AVAILABLE));
        announcer.announce();
        broker.sent.clear();

        fleetIs(scooter("TR-007", acacias, ScooterStatus.MAINTENANCE));
        announcer.announce();
        assertThat(broker.sent).isEmpty();

        fleetIs(scooter("TR-007", acacias, ScooterStatus.IN_USE));
        announcer.announce();
        assertThat(JsonPath.<Boolean>read(broker.sent.get(TR_007), "$.data.inUse")).isTrue();

        fleetIs(scooter("TR-007", hub(13L, null), ScooterStatus.AVAILABLE));
        announcer.announce();
        assertThat(JsonPath.<String>read(broker.sent.get(TR_007), "$.data.hubId")).isEqualTo("hub-13");
    }

    /** An empty retained message is how MQTT removes one, so the simulator stops reporting that scooter. */
    @Test
    @Requirement("SCRUM-100")
    void aRetiredScooterLeavesTheFleet() {
        fleetIs(scooter("TR-007", acacias, ScooterStatus.RETIRED));

        announcer.announce();

        assertThat(broker.sent).containsExactly(Map.entry(TR_007, ""));
    }

    /** A broker that restarted has forgotten the retained messages. */
    @Test
    @Requirement("SCRUM-99")
    void afterANewConnectionTheWholeFleetIsAnnouncedAgain() {
        fleetIs(scooter("TR-007", acacias, ScooterStatus.AVAILABLE));
        announcer.announce();
        broker.sent.clear();

        broker.connectedSince = NOW.plusSeconds(60);
        announcer.announce();

        assertThat(broker.sent).containsOnlyKeys(TR_007);
    }

    @Test
    @Requirement("SCRUM-99")
    void withoutAConnectionNothingIsSentAndWhatFailedIsSentLater() {
        broker.connectedSince = null;
        announcer.announce();
        assertThat(broker.sent).isEmpty();

        fleetIs(scooter("TR-007", acacias, ScooterStatus.AVAILABLE));
        broker.connectedSince = NOW;
        broker.failing = true;
        announcer.announce();
        assertThat(broker.sent).isEmpty();

        broker.failing = false;
        announcer.announce();
        assertThat(broker.sent).containsOnlyKeys(TR_007);
    }

    private void fleetIs(Scooter... scooters) {
        when(fleet.wholeFleet()).thenReturn(List.of(scooters));
    }

    private static Scooter scooter(String code, Hub hub, ScooterStatus status) {
        return new Scooter(code, hub, status);
    }

    private static Hub hub(long id, GeoPoint location) {
        Hub hub = new Hub("Hub Bloco A", "A", 8);
        ReflectionTestUtils.setField(hub, "id", id);
        hub.locateAt(location);
        return hub;
    }

    /** Keeps the last retained message of each topic, as a broker does. */
    private static class FakeBroker implements FleetAnnouncer.Broker {
        private final Map<String, String> sent = new LinkedHashMap<>();
        private Instant connectedSince = NOW;
        private boolean failing;

        @Override
        public Optional<Instant> connectedSince() {
            return Optional.ofNullable(connectedSince);
        }

        @Override
        public boolean publishRetained(String topic, byte[] payload) {
            if (failing) {
                return false;
            }
            sent.put(topic, new String(payload, StandardCharsets.UTF_8));
            return true;
        }
    }
}
