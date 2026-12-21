package pt.ua.tqs.alocar.adapters.telemetry;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.tqs.alocar.adapters.telemetry.TelemetryMessage.FaultRaised;
import pt.ua.tqs.alocar.adapters.telemetry.TelemetryMessage.Ignored;
import pt.ua.tqs.alocar.adapters.telemetry.TelemetryMessage.Reading;
import pt.ua.tqs.alocar.application.DockingService;
import pt.ua.tqs.alocar.application.TelemetryService;

/** SCRUM-362: each message read from the broker is handed to the telemetry service, or dropped. */
@ExtendWith(MockitoExtension.class)
class TelemetryMessageHandlerTest {

    private static final String TOPIC = "fleet/alocar/vehicles/TR-001/telemetry";
    private static final byte[] PAYLOAD = {1};
    private static final Instant AT = Instant.parse("2026-11-23T08:35:00Z");

    @Mock
    private TelemetryMessageReader reader;

    @Mock
    private TelemetryService telemetry;

    @Mock
    private DockingService docking;

    @Test
    @Requirement("SCRUM-100")
    void aReadingIsRecorded() {
        when(reader.read(TOPIC, PAYLOAD)).thenReturn(new Reading("TR-001", AT, 40.6405, -8.6538, 12.5, false, null));

        new TelemetryMessageHandler(reader, telemetry, docking).handle(TOPIC, PAYLOAD);

        verify(telemetry).record("TR-001", AT, 40.6405, -8.6538, 12.5);
    }

    /** US04: only a reading that was kept may end a use; a repeated or old one may not. */
    @Test
    @Requirement("SCRUM-92")
    void aKeptReadingTellsAtWhichHubTheScooterIsLocked() {
        when(reader.read(TOPIC, PAYLOAD)).thenReturn(new Reading("TR-001", AT, 40.6405, -8.6538, 0.0, true, "hub-01"));
        when(telemetry.record("TR-001", AT, 40.6405, -8.6538, 0.0)).thenReturn(true, false);
        TelemetryMessageHandler handler = new TelemetryMessageHandler(reader, telemetry, docking);

        handler.handle(TOPIC, PAYLOAD);
        handler.handle(TOPIC, PAYLOAD);

        verify(docking, times(1)).onReading("TR-001", AT, true, "hub-01");
    }

    /** Without GPS (a garage) there is no position to keep, but the lock still says where the scooter is. */
    @Test
    @Requirement("SCRUM-92")
    void aReadingWithoutPositionStillTellsAtWhichHubTheScooterIsLocked() {
        when(reader.read(TOPIC, PAYLOAD)).thenReturn(new Reading("TR-001", AT, null, null, 0.0, true, "hub-01"));

        new TelemetryMessageHandler(reader, telemetry, docking).handle(TOPIC, PAYLOAD);

        verify(docking).onReading("TR-001", AT, true, "hub-01");
        verifyNoInteractions(telemetry);
    }

    @Test
    @Requirement("SCRUM-101")
    void aRaisedFaultOpensATicket() {
        when(reader.read(TOPIC, PAYLOAD))
                .thenReturn(new FaultRaised("TR-001", AT, "BRAKE_WEAR", "WARNING", "Rear brake pad below threshold"));

        new TelemetryMessageHandler(reader, telemetry, docking).handle(TOPIC, PAYLOAD);

        verify(telemetry).faultRaised("TR-001", "BRAKE_WEAR", "WARNING", "Rear brake pad below threshold", AT);
    }

    @Test
    void ignoredAndInvalidMessagesReachNoService() {
        when(reader.read(TOPIC, PAYLOAD))
                .thenReturn(new Ignored("FAULT_CLEARED"))
                .thenThrow(new InvalidTelemetryMessageException("bad"));
        TelemetryMessageHandler handler = new TelemetryMessageHandler(reader, telemetry, docking);

        handler.handle(TOPIC, PAYLOAD);
        handler.handle(TOPIC, PAYLOAD);

        verifyNoInteractions(telemetry, docking);
    }

    @Test
    void aFailureOfTheServiceDoesNotReachTheBrokerClient() {
        // An exception thrown back to the MQTT client would drop the connection.
        when(reader.read(TOPIC, PAYLOAD)).thenReturn(new Reading("TR-001", AT, 40.6405, -8.6538, 12.5, false, null));
        doThrow(new IllegalStateException("database down"))
                .when(telemetry)
                .record(any(), any(), anyDouble(), anyDouble(), any());

        assertThatCode(() -> new TelemetryMessageHandler(reader, telemetry, docking).handle(TOPIC, PAYLOAD))
                .doesNotThrowAnyException();
    }
}
