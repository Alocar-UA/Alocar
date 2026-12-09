package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.GeoPoint;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterAlert;
import pt.ua.tqs.alocar.domain.ScooterAlertRepository;
import pt.ua.tqs.alocar.domain.ScooterPosition;
import pt.ua.tqs.alocar.domain.ScooterPositionRepository;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;
import pt.ua.tqs.alocar.domain.TelemetryReading;
import pt.ua.tqs.alocar.domain.TelemetryReadingRepository;

/**
 * US12 (BR9): the live map shows every scooter of the franchise (or of a residence, for its manager)
 * at its last reported position; a scooter that never reported has no position yet. The route of a
 * possible theft is the readings of the scooter since the alert opened, until it closed.
 */
@ExtendWith(MockitoExtension.class)
class LiveMapServiceTest {

    private static final Instant OPENED = Instant.parse("2026-11-23T08:35:00Z");
    private static final Instant NOW = OPENED.plusSeconds(600);
    private static final GeoPoint AWAY = new GeoPoint(40.6400, -8.6500);

    @Mock
    private ScooterRepository scooters;

    @Mock
    private ScooterPositionRepository positions;

    @Mock
    private TelemetryReadingRepository readings;

    @Mock
    private ScooterAlertRepository alerts;

    @Mock
    private FranchiseRepository franchises;

    @Mock
    private SubfleetRepository subfleets;

    private Scooter tr001;
    private Scooter tr002;
    private LiveMapService service;

    @BeforeEach
    void setUp() {
        Subfleet acacias = withId(new Subfleet(new Franchise("Vale da Ria"), "Residencial Quinta das Acácias"), 1L);
        Hub blocoA = withId(new Hub("Hub Bloco A", "A", 8, acacias, null, null), 10L);
        tr001 = withId(new Scooter("TR-001", blocoA, ScooterStatus.AVAILABLE), 1000L);
        tr002 = withId(new Scooter("TR-002", blocoA, ScooterStatus.IN_USE), 1001L);
        lenient().when(franchises.existsById(7L)).thenReturn(true);
        lenient().when(subfleets.existsById(1L)).thenReturn(true);
        service = new LiveMapService(
                scooters, positions, readings, alerts, franchises, subfleets, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @Requirement("SCRUM-100")
    void everyScooterOfTheFranchiseIsOnTheMapWithItsLastPositionIfItHasOne() {
        ScooterPosition position = mock(ScooterPosition.class);
        when(position.getScooterId()).thenReturn(1001L);
        when(scooters.findByHubSubfleetFranchiseIdOrderByCodeAsc(7L)).thenReturn(List.of(tr001, tr002));
        when(positions.findByScooterIdIn(anyCollection())).thenReturn(List.of(position));

        List<ScooterOnMap> map = service.ofFranchise(7L);

        assertThat(map).extracting(ScooterOnMap::scooter).containsExactly(tr001, tr002);
        assertThat(map.get(0).position()).isNull();
        assertThat(map.get(1).position()).isSameAs(position);
    }

    @Test
    @Requirement("SCRUM-100")
    void theManagerSeesTheScootersOfTheirResidence() {
        when(scooters.findByHubSubfleetIdOrderByCodeAsc(1L)).thenReturn(List.of(tr001));
        when(positions.findByScooterIdIn(anyCollection())).thenReturn(List.of());

        assertThat(service.ofSubfleet(1L)).extracting(ScooterOnMap::scooter).containsExactly(tr001);
    }

    @Test
    @Requirement("SCRUM-100")
    void anUnknownFranchiseOrResidenceIsNotFound() {
        assertThatThrownBy(() -> service.ofFranchise(99L)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.ofSubfleet(99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @Requirement("SCRUM-100")
    void theRouteOfAnOpenTheftAlertRunsFromItsOpeningUntilNow() {
        ScooterAlert theft = withId(ScooterAlert.theft(tr001, AWAY, OPENED), 5L);
        when(alerts.findWithScooterById(5L)).thenReturn(Optional.of(theft));
        TelemetryReading reading = new TelemetryReading(tr001, OPENED, 40.64, -8.65, 12.0, OPENED);
        when(readings.findByScooterIdAndRecordedAtBetweenOrderByRecordedAtAsc(1000L, OPENED, NOW))
                .thenReturn(List.of(reading));

        assertThat(service.route(5L)).containsExactly(reading);
    }

    @Test
    @Requirement("SCRUM-100")
    void theRouteOfAClosedTheftAlertEndsWhenItClosed() {
        ScooterAlert theft = withId(ScooterAlert.theft(tr001, AWAY, OPENED), 5L);
        theft.recover(OPENED.plusSeconds(60));
        when(alerts.findWithScooterById(5L)).thenReturn(Optional.of(theft));

        service.route(5L);

        verify(readings).findByScooterIdAndRecordedAtBetweenOrderByRecordedAtAsc(1000L, OPENED, OPENED.plusSeconds(60));
    }

    /** RGPD: the route of a scooter is only kept for a possible theft, never for speeding. */
    @Test
    @Requirement("SCRUM-100")
    void aSpeedingAlertHasNoRoute() {
        when(alerts.findWithScooterById(6L))
                .thenReturn(Optional.of(withId(ScooterAlert.speeding(tr002, AWAY, 36.0, OPENED), 6L)));

        assertThatThrownBy(() -> service.route(6L))
                .isInstanceOfSatisfying(
                        BusinessRuleException.class,
                        e -> assertThat(e.getRule()).isEqualTo(AlertService.ALERT_WRONG_KIND));
    }

    @Test
    @Requirement("SCRUM-100")
    void anUnknownAlertHasNoRoute() {
        when(alerts.findWithScooterById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.route(9L)).isInstanceOf(NotFoundException.class);
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
