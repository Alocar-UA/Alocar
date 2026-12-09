package pt.ua.tqs.alocar.adapters.telemetry;

/** SCRUM-362: a message that does not follow the telemetry contract 1.x; it is logged and dropped. */
public class InvalidTelemetryMessageException extends RuntimeException {

    public InvalidTelemetryMessageException(String message) {
        super(message);
    }
}
