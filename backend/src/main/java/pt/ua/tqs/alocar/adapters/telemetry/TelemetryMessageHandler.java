package pt.ua.tqs.alocar.adapters.telemetry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pt.ua.tqs.alocar.adapters.telemetry.TelemetryMessage.FaultRaised;
import pt.ua.tqs.alocar.adapters.telemetry.TelemetryMessage.Ignored;
import pt.ua.tqs.alocar.adapters.telemetry.TelemetryMessage.Reading;
import pt.ua.tqs.alocar.application.TelemetryService;

/**
 * SCRUM-362: hands each message from the broker to the telemetry service. Nothing is thrown back to
 * the MQTT client (it would drop the connection): invalid messages and failures are logged and the
 * message is dropped; the next reading arrives 5 s later.
 */
public class TelemetryMessageHandler {

    private static final Logger LOG = LoggerFactory.getLogger(TelemetryMessageHandler.class);

    private final TelemetryMessageReader reader;
    private final TelemetryService telemetry;

    public TelemetryMessageHandler(TelemetryMessageReader reader, TelemetryService telemetry) {
        this.reader = reader;
        this.telemetry = telemetry;
    }

    public void handle(String topic, byte[] payload) {
        try {
            switch (reader.read(topic, payload)) {
                case Reading r -> telemetry.record(r.vehicleId(), r.recordedAt(), r.latitude(), r.longitude(), r.speedKmh());
                case FaultRaised f ->
                    telemetry.faultRaised(f.vehicleId(), f.faultCode(), f.severity(), f.description(), f.detectedAt());
                case Ignored i -> LOG.debug("Message on {} ignored: {}", topic, i.reason());
            }
        } catch (InvalidTelemetryMessageException e) {
            LOG.warn("Invalid telemetry message on {} dropped: {}", topic, e.getMessage());
        } catch (RuntimeException e) {
            LOG.error("Telemetry message on {} could not be handled", topic, e);
        }
    }
}
