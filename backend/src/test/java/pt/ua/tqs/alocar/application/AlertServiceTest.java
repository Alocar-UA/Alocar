package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.domain.AlertKind;
import pt.ua.tqs.alocar.domain.AlertPolicy;
import pt.ua.tqs.alocar.domain.AlertStatus;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.GeoPoint;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.MaintenancePolicy;
import pt.ua.tqs.alocar.domain.MaintenanceTicket;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterAlert;
import pt.ua.tqs.alocar.domain.ScooterAlertRepository;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/**
 * US12 (BR10, revised): each kept reading may open an alert (speeding above 35 km/h; possible theft of an
 * available scooter more than 50 m from its hub) or close one (the scooter is back at its hub). The
 * franchisee then deals with the open alerts. SLO4: how long after the reading the alert is open.
 */
@ExtendWith(MockitoExtension.class)
class AlertServiceTest {

    private static final Instant RECORDED = Instant.parse("2026-12-08T10:00:00Z");
    private static final Instant NOW = RECORDED.plusSeconds(1);
    private static final double METERS_PER_DEGREE = 6_371_000 * Math.PI / 180;
    private static final GeoPoint HUB = new GeoPoint(40.6304, -8.6576);
    private static final GeoPoint NEAR = north(30);
    private static final GeoPoint AWAY = north(60);
    private static final long ALERT = 9L;

    @Mock
    private ScooterAlertRepository alerts;

    @Mock
    private ScooterRepository scooters;

    @Mock
    private FranchiseRepository franchises;

    @Mock
    private SubfleetRepository subfleets;

    @Mock
    private MaintenanceService maintenance;

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private AlertService service;
    private Hub hub;
    private Scooter scooter;

    @BeforeEach
    void setUp() {
        service = new AlertService(
                alerts,
                scooters,
                franchises,
                subfleets,
                maintenance,
                new AlertPolicy(35.0, 50.0),
                registry,
                Clock.fixed(NOW, ZoneId.of("Europe/Lisbon")));
        hub = new Hub("Hub Garagem Central", "Garagem", 8);
        hub.locateAt(HUB);
        scooter = scooter(ScooterStatus.AVAILABLE);
        lenient().when(alerts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    // --- readings ---

    @Test
    @Requirement("SCRUM-100")
    void br10ASpeedAboveTheLimitOpensASpeedingAlert() {
        service.onReading(scooter, NEAR, 36.0, RECORDED);

        ScooterAlert alert = savedAlert();
        assertThat(alert.getKind()).isEqualTo(AlertKind.SPEEDING);
        assertThat(alert.getSpeedKmh()).isEqualTo(36.0);
        assertThat(alert.getPosition()).isEqualTo(NEAR);
        assertThat(alert.getOpenedAt()).isEqualTo(RECORDED);
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.AVAILABLE);
    }

    @Test
    @Requirement("SCRUM-100")
    void br10ExactlyTheLimitOpensNoAlert() {
        service.onReading(scooter, NEAR, 35.0, RECORDED);

        verify(alerts, never()).save(any());
    }

    @Test
    @Requirement("SCRUM-100")
    void aScooterThatKeepsSpeedingKeepsItsOneOpenAlert() {
        when(alerts.findByScooterIdAndKindAndStatus(6L, AlertKind.SPEEDING, AlertStatus.OPEN))
                .thenReturn(Optional.of(ScooterAlert.speeding(scooter, NEAR, 36.0, RECORDED.minusSeconds(5))));

        service.onReading(scooter, NEAR, 40.0, RECORDED);

        verify(alerts, never()).save(any());
    }

    @Test
    @Requirement("SCRUM-100")
    void aScooterInUseIsAlsoAlertedForSpeeding() {
        Scooter inUse = scooter(ScooterStatus.IN_USE);

        service.onReading(inUse, AWAY, 40.0, RECORDED);

        assertThat(savedAlert().getKind()).isEqualTo(AlertKind.SPEEDING);
        assertThat(inUse.getStatus()).isEqualTo(ScooterStatus.IN_USE);
    }

    @Test
    @Requirement("SCRUM-100")
    void br10AnAvailableScooterAwayFromItsHubMayHaveBeenStolen() {
        service.onReading(scooter, AWAY, 10.0, RECORDED);

        ScooterAlert alert = savedAlert();
        assertThat(alert.getKind()).isEqualTo(AlertKind.THEFT);
        assertThat(alert.getPosition()).isEqualTo(AWAY);
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.POSSIBLE_THEFT);
        verify(scooters).saveAndFlush(scooter);
    }

    @Test
    @Requirement("SCRUM-100")
    void aScooterInUseAwayFromItsHubIsBeingRidden() {
        Scooter inUse = scooter(ScooterStatus.IN_USE);

        service.onReading(inUse, AWAY, 20.0, RECORDED);

        verify(alerts, never()).save(any());
        assertThat(inUse.getStatus()).isEqualTo(ScooterStatus.IN_USE);
    }

    @Test
    @Requirement("SCRUM-100")
    void aScooterWithinTheRadiusIsAtItsHub() {
        service.onReading(scooter, NEAR, 0.0, RECORDED);

        verify(alerts, never()).save(any());
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.AVAILABLE);
    }

    @Test
    @Requirement("SCRUM-100")
    void aHubThatIsNotOnTheMapRaisesNoTheftAlert() {
        Scooter elsewhere = new Scooter("TR-001", new Hub("Hub Bloco A", "A", 8), ScooterStatus.AVAILABLE);

        service.onReading(elsewhere, AWAY, 0.0, RECORDED);

        verify(alerts, never()).save(any());
    }

    @Test
    @Requirement("SCRUM-100")
    void aScooterBackAtItsHubIsRecoveredByItself() {
        Scooter flagged = scooter(ScooterStatus.POSSIBLE_THEFT);
        ScooterAlert theft = ScooterAlert.theft(flagged, AWAY, RECORDED.minusSeconds(60));
        when(alerts.findByScooterIdAndKindAndStatus(6L, AlertKind.THEFT, AlertStatus.OPEN))
                .thenReturn(Optional.of(theft));

        service.onReading(flagged, NEAR, 0.0, RECORDED);

        assertThat(theft.getStatus()).isEqualTo(AlertStatus.RECOVERED);
        assertThat(theft.getClosedAt()).isEqualTo(NOW);
        assertThat(flagged.getStatus()).isEqualTo(ScooterStatus.AVAILABLE);
        verify(scooters).saveAndFlush(flagged);
    }

    /** BR11: the scooter detected a fault while it was away, so it cannot be picked up yet. */
    @Test
    @Requirement("SCRUM-101")
    void br11AScooterBackAtItsHubWithAnOpenTicketGoesToMaintenance() {
        Scooter flagged = scooter(ScooterStatus.POSSIBLE_THEFT);
        ScooterAlert theft = ScooterAlert.theft(flagged, AWAY, RECORDED.minusSeconds(60));
        when(alerts.findByScooterIdAndKindAndStatus(6L, AlertKind.THEFT, AlertStatus.OPEN))
                .thenReturn(Optional.of(theft));
        when(maintenance.hasOpenTicket(6L)).thenReturn(true);

        service.onReading(flagged, NEAR, 0.0, RECORDED);

        assertThat(theft.getStatus()).isEqualTo(AlertStatus.RECOVERED);
        assertThat(flagged.getStatus()).isEqualTo(ScooterStatus.MAINTENANCE);
    }

    @Test
    @Requirement("SCRUM-100")
    void aScooterStillAwayKeepsItsTheftAlert() {
        Scooter flagged = scooter(ScooterStatus.POSSIBLE_THEFT);

        service.onReading(flagged, AWAY, 15.0, RECORDED);

        verify(alerts, never()).save(any());
        assertThat(flagged.getStatus()).isEqualTo(ScooterStatus.POSSIBLE_THEFT);
    }

    /** SLO4: the alert is open within 15 s of the reading; the timer measures it for Prometheus. */
    @Test
    @Requirement("SCRUM-100")
    void slo4EachOpenedAlertIsCountedAndTimedFromItsReading() {
        service.onReading(scooter, AWAY, 36.0, RECORDED);

        assertThat(registry.get("alocar.alerts.opened").tag("kind", "SPEEDING").counter().count()).isEqualTo(1);
        assertThat(registry.get("alocar.alerts.opened").tag("kind", "THEFT").counter().count()).isEqualTo(1);
        assertThat(registry.get("alocar.alerts.detection").timer().count()).isEqualTo(2);
        assertThat(registry.get("alocar.alerts.detection").timer().max(TimeUnit.MILLISECONDS)).isEqualTo(1000);
    }

    // --- what the franchisee does ---

    @Test
    @Requirement("SCRUM-100")
    void theFranchiseeDismissesASpeedingAlert() {
        ScooterAlert alert = stored(ScooterAlert.speeding(scooter, NEAR, 36.0, RECORDED));

        assertThat(service.dismiss(ALERT).getStatus()).isEqualTo(AlertStatus.DISMISSED);
        assertThat(alert.getClosedAt()).isEqualTo(NOW);
    }

    @Test
    @Requirement("SCRUM-101")
    void aSpeedingAlertBecomesAMaintenanceTicket() {
        ScooterAlert alert = stored(ScooterAlert.speeding(scooter, NEAR, 36.0, RECORDED));
        MaintenanceTicket ticket = MaintenanceTicket.open(
                scooter, "Excesso de velocidade", NOW, new MaintenancePolicy(Duration.ofHours(48)));
        when(maintenance.openDetectedFault(eq("TR-006"), contains("36"), eq(NOW))).thenReturn(Optional.of(ticket));

        MaintenanceTicket opened = service.openTicket(ALERT);

        assertThat(opened).isSameAs(ticket);
        assertThat(alert.getStatus()).isEqualTo(AlertStatus.TICKET_OPENED);
        assertThat(alert.getTicket()).isSameAs(ticket);
    }

    @Test
    @Requirement("SCRUM-101")
    void noSecondTicketForAScooterThatAlreadyHasOne() {
        ScooterAlert alert = stored(ScooterAlert.speeding(scooter, NEAR, 36.0, RECORDED));
        when(maintenance.openDetectedFault(anyString(), anyString(), any())).thenReturn(Optional.empty());

        assertRefused(() -> service.openTicket(ALERT), AlertService.SCOOTER_HAS_OPEN_TICKET);
        assertThat(alert.isOpen()).isTrue();
    }

    @Test
    @Requirement("SCRUM-101")
    void noTicketForAScooterThatMayHaveBeenStolen() {
        Scooter flagged = scooter(ScooterStatus.POSSIBLE_THEFT);
        ScooterAlert alert = stored(ScooterAlert.speeding(flagged, AWAY, 36.0, RECORDED));

        assertRefused(() -> service.openTicket(ALERT), AlertService.SCOOTER_POSSIBLY_STOLEN);
        verify(maintenance, never()).openDetectedFault(anyString(), anyString(), any());
        assertThat(alert.isOpen()).isTrue();
    }

    @Test
    @Requirement("SCRUM-100")
    void theFranchiseeFindsAScooterThatMayHaveBeenStolen() {
        Scooter flagged = scooter(ScooterStatus.POSSIBLE_THEFT);
        ScooterAlert alert = stored(ScooterAlert.theft(flagged, AWAY, RECORDED));

        service.markRecovered(ALERT);

        assertThat(alert.getStatus()).isEqualTo(AlertStatus.RECOVERED);
        assertThat(flagged.getStatus()).isEqualTo(ScooterStatus.AVAILABLE);
    }

    @Test
    @Requirement("SCRUM-101")
    void br11AScooterFoundWithAnOpenTicketGoesToMaintenance() {
        Scooter flagged = scooter(ScooterStatus.POSSIBLE_THEFT);
        ScooterAlert alert = stored(ScooterAlert.theft(flagged, AWAY, RECORDED));
        when(maintenance.hasOpenTicket(6L)).thenReturn(true);

        service.markRecovered(ALERT);

        assertThat(alert.getStatus()).isEqualTo(AlertStatus.RECOVERED);
        assertThat(flagged.getStatus()).isEqualTo(ScooterStatus.MAINTENANCE);
    }

    @Test
    @Requirement("SCRUM-100")
    void theFranchiseeGivesUpALostScooter() {
        Scooter flagged = scooter(ScooterStatus.POSSIBLE_THEFT);
        ScooterAlert alert = stored(ScooterAlert.theft(flagged, AWAY, RECORDED));

        service.markLost(ALERT);

        assertThat(alert.getStatus()).isEqualTo(AlertStatus.LOST);
        assertThat(flagged.getStatus()).isEqualTo(ScooterStatus.RETIRED);
    }

    @Test
    @Requirement("SCRUM-100")
    void eachKindOfAlertHasItsOwnActions() {
        stored(ScooterAlert.speeding(scooter, NEAR, 36.0, RECORDED));
        assertRefused(() -> service.markRecovered(ALERT), AlertService.ALERT_WRONG_KIND);
        assertRefused(() -> service.markLost(ALERT), AlertService.ALERT_WRONG_KIND);

        stored(ScooterAlert.theft(scooter(ScooterStatus.POSSIBLE_THEFT), AWAY, RECORDED));
        assertRefused(() -> service.dismiss(ALERT), AlertService.ALERT_WRONG_KIND);
        assertRefused(() -> service.openTicket(ALERT), AlertService.ALERT_WRONG_KIND);
    }

    @Test
    @Requirement("SCRUM-100")
    void aClosedAlertIsNotDealtWithAgain() {
        ScooterAlert alert = stored(ScooterAlert.speeding(scooter, NEAR, 36.0, RECORDED));
        alert.dismiss(NOW);

        assertRefused(() -> service.dismiss(ALERT), AlertService.ALERT_CLOSED);
        assertRefused(() -> service.openTicket(ALERT), AlertService.ALERT_CLOSED);
    }

    @Test
    @Requirement("SCRUM-100")
    void anUnknownAlertIsNotFound() {
        assertThatThrownBy(() -> service.dismiss(999L)).isInstanceOf(NotFoundException.class);
    }

    // --- lists ---

    @Test
    @Requirement("SCRUM-100")
    void alertsOfAFranchiseOrOfAResidence() {
        ScooterAlert alert = ScooterAlert.speeding(scooter, NEAR, 36.0, RECORDED);
        when(franchises.existsById(1L)).thenReturn(true);
        when(subfleets.existsById(10L)).thenReturn(true);
        when(alerts.findOfFranchise(1L, AlertStatus.OPEN)).thenReturn(List.of(alert));
        when(alerts.findOfSubfleet(10L, AlertStatus.OPEN)).thenReturn(List.of(alert));

        assertThat(service.alertsOfFranchise(1L, AlertStatus.OPEN)).containsExactly(alert);
        assertThat(service.alertsOfSubfleet(10L, AlertStatus.OPEN)).containsExactly(alert);
    }

    @Test
    @Requirement("SCRUM-100")
    void alertsOfAnUnknownFranchiseOrResidenceAreNotFound() {
        assertThatThrownBy(() -> service.alertsOfFranchise(99L, AlertStatus.OPEN))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.alertsOfSubfleet(99L, AlertStatus.OPEN))
                .isInstanceOf(NotFoundException.class);
    }

    // --- helpers ---

    private Scooter scooter(ScooterStatus status) {
        Scooter created = new Scooter("TR-006", hub, status);
        ReflectionTestUtils.setField(created, "id", 6L);
        return created;
    }

    private ScooterAlert stored(ScooterAlert alert) {
        ReflectionTestUtils.setField(alert, "id", ALERT);
        when(alerts.findWithScooterById(ALERT)).thenReturn(Optional.of(alert));
        return alert;
    }

    private ScooterAlert savedAlert() {
        ArgumentCaptor<ScooterAlert> saved = ArgumentCaptor.forClass(ScooterAlert.class);
        verify(alerts).save(saved.capture());
        return saved.getValue();
    }

    private static GeoPoint north(double meters) {
        return new GeoPoint(HUB.latitude() + meters / METERS_PER_DEGREE, HUB.longitude());
    }

    private static void assertRefused(Runnable call, String rule) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(BusinessRuleException.class, e -> assertThat(e.getRule()).isEqualTo(rule));
    }
}
