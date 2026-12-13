package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.domain.GeoPoint;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.MaintenancePolicy;
import pt.ua.tqs.alocar.domain.MaintenanceTicket;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterPositionRepository;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.TelemetryReading;
import pt.ua.tqs.alocar.domain.TelemetryReadingRepository;

/** BR9 (SCRUM-362): each reading sent by a scooter is kept and moves the scooter on the map. */
@ExtendWith(MockitoExtension.class)
class TelemetryServiceTest {

    private static final Instant RECORDED = Instant.parse("2026-11-23T08:35:00Z");
    private static final Instant NOW = Instant.parse("2026-11-23T08:35:01Z");

    @Mock
    private ScooterRepository scooters;

    @Mock
    private ScooterPositionRepository positions;

    @Mock
    private TelemetryReadingRepository readings;

    @Mock
    private MaintenanceService maintenance;

    @Mock
    private AlertService alerts;

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private TelemetryService service;
    private Scooter scooter;

    @BeforeEach
    void setUp() {
        service = new TelemetryService(
                scooters,
                positions,
                readings,
                maintenance,
                alerts,
                registry,
                Clock.fixed(NOW, ZoneId.of("Europe/Lisbon")));
        scooter = new Scooter("TR-001", new Hub("Hub Bloco A", "A", 8), ScooterStatus.AVAILABLE);
        ReflectionTestUtils.setField(scooter, "id", 1L);
    }

    @Test
    @Requirement("SCRUM-100")
    void aNewReadingIsKeptAndMovesTheScooter() {
        when(scooters.findByCode("TR-001")).thenReturn(Optional.of(scooter));
        when(positions.moveTo(1L, 40.6405, -8.6538, 12.5, RECORDED)).thenReturn(1);

        boolean recorded = service.record("TR-001", RECORDED, 40.6405, -8.6538, 12.5);

        assertThat(recorded).isTrue();
        ArgumentCaptor<TelemetryReading> saved = ArgumentCaptor.forClass(TelemetryReading.class);
        verify(readings).save(saved.capture());
        assertThat(saved.getValue().getScooter()).isSameAs(scooter);
        assertThat(saved.getValue().getRecordedAt()).isEqualTo(RECORDED);
        assertThat(saved.getValue().getLatitude()).isEqualTo(40.6405);
        assertThat(saved.getValue().getLongitude()).isEqualTo(-8.6538);
        assertThat(saved.getValue().getSpeedKmh()).isEqualTo(12.5);
        assertThat(saved.getValue().getReceivedAt()).isEqualTo(NOW);
        // US12 (BR10): the kept reading may open or close an alert.
        verify(alerts).onReading(scooter, new GeoPoint(40.6405, -8.6538), 12.5, RECORDED);
    }

    @Test
    @Requirement("SCRUM-100")
    void aReadingNotNewerThanTheLastOneIsIgnored() {
        // A repeated delivery (MQTT QoS 1) or an old retained message: the position did not move.
        when(scooters.findByCode("TR-001")).thenReturn(Optional.of(scooter));
        when(positions.moveTo(1L, 40.6405, -8.6538, 12.5, RECORDED)).thenReturn(0);

        assertThat(service.record("TR-001", RECORDED, 40.6405, -8.6538, 12.5)).isFalse();
        verify(readings, never()).save(any());
        verify(alerts, never()).onReading(any(), any(), any(), any());
    }

    /** SLO3: each kept reading records how late it is processed, from its own time to now (1 s here). */
    @Test
    @Requirement("SCRUM-100")
    void slo3AKeptReadingRecordsItsDelay() {
        when(scooters.findByCode("TR-001")).thenReturn(Optional.of(scooter));
        when(positions.moveTo(1L, 40.6405, -8.6538, 12.5, RECORDED)).thenReturn(1);

        service.record("TR-001", RECORDED, 40.6405, -8.6538, 12.5);

        Timer delay = registry.get("alocar.telemetry.delay").timer();
        assertThat(delay.count()).isEqualTo(1);
        assertThat(delay.totalTime(TimeUnit.MILLISECONDS)).isEqualTo(1_000.0);
    }

    @Test
    @Requirement("SCRUM-100")
    void slo3AnIgnoredReadingRecordsNoDelay() {
        when(scooters.findByCode("TR-001")).thenReturn(Optional.of(scooter));
        when(positions.moveTo(1L, 40.6405, -8.6538, 12.5, RECORDED)).thenReturn(0);

        service.record("TR-001", RECORDED, 40.6405, -8.6538, 12.5);

        assertThat(registry.get("alocar.telemetry.delay").timer().count()).isZero();
    }

    /** A scooter whose clock runs ahead sends readings "from the future": they count as no delay. */
    @Test
    @Requirement("SCRUM-100")
    void slo3AReadingAheadOfTheServerClockCountsAsNoDelay() {
        Instant ahead = NOW.plusSeconds(2);
        when(scooters.findByCode("TR-001")).thenReturn(Optional.of(scooter));
        when(positions.moveTo(1L, 40.6405, -8.6538, 12.5, ahead)).thenReturn(1);

        service.record("TR-001", ahead, 40.6405, -8.6538, 12.5);

        Timer delay = registry.get("alocar.telemetry.delay").timer();
        assertThat(delay.count()).isEqualTo(1);
        assertThat(delay.totalTime(TimeUnit.MILLISECONDS)).isZero();
    }

    @Test
    @Requirement("SCRUM-100")
    void aReadingOfAnUnknownScooterIsIgnored() {
        when(scooters.findByCode("LOAD-0001")).thenReturn(Optional.empty());

        assertThat(service.record("LOAD-0001", RECORDED, 40.6405, -8.6538, 12.5)).isFalse();
        verify(positions, never()).moveTo(anyLong(), anyDouble(), anyDouble(), any(), any());
        verify(readings, never()).save(any());
        verify(alerts, never()).onReading(any(), any(), any(), any());
    }

    @Test
    @Requirement("SCRUM-101")
    void aFaultTheScooterDetectsOpensATicketWithItsCodeSeverityAndDescription() {
        when(maintenance.openDetectedFault(
                        "TR-001", "Avaria detetada pela trotinete: BRAKE_WEAR (WARNING): Rear brake pad below threshold", RECORDED))
                .thenReturn(Optional.of(ticket()));

        assertThat(service.faultRaised("TR-001", "BRAKE_WEAR", "WARNING", "Rear brake pad below threshold", RECORDED))
                .isTrue();
    }

    @Test
    @Requirement("SCRUM-101")
    void aFaultWithoutDescriptionNamesOnlyItsCodeAndSeverity() {
        when(maintenance.openDetectedFault("TR-001", "Avaria detetada pela trotinete: BATTERY_FAULT (CRITICAL)", RECORDED))
                .thenReturn(Optional.of(ticket()));

        assertThat(service.faultRaised("TR-001", "BATTERY_FAULT", "CRITICAL", null, RECORDED)).isTrue();
    }

    @Test
    @Requirement("SCRUM-101")
    void aFaultThatOpensNoTicketIsReported() {
        when(maintenance.openDetectedFault(any(), any(), any())).thenReturn(Optional.empty());

        assertThat(service.faultRaised("TR-001", "BRAKE_WEAR", "INFO", " ", RECORDED)).isFalse();
        verify(maintenance).openDetectedFault("TR-001", "Avaria detetada pela trotinete: BRAKE_WEAR (INFO)", RECORDED);
    }

    private MaintenanceTicket ticket() {
        return MaintenanceTicket.open(scooter, "-", NOW, new MaintenancePolicy(Duration.ofHours(48)));
    }
}
