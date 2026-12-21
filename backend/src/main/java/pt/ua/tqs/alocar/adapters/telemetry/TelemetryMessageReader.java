package pt.ua.tqs.alocar.adapters.telemetry;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import pt.ua.tqs.alocar.adapters.telemetry.TelemetryMessage.FaultRaised;
import pt.ua.tqs.alocar.adapters.telemetry.TelemetryMessage.Ignored;
import pt.ua.tqs.alocar.adapters.telemetry.TelemetryMessage.Reading;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * SCRUM-362: reads the messages of the fleet simulator's MQTT contract 1.x (simulator/contract): topic
 * fleet/{fleetId}/vehicles/{vehicleId}/telemetry or .../events, JSON envelope with schemaVersion,
 * type, timestamp (UTC), fleetId, vehicleId and data.
 *
 * <p>A tolerant reader: it checks the envelope and the fields the backend uses (position, speed, fault
 * code and severity) and ignores the others, so a newer minor version (1.x) is still read, as the
 * contract asks of consumers. Another major version is refused.
 */
public class TelemetryMessageReader {

    private static final Pattern TOPIC =
            Pattern.compile("^fleet/([A-Za-z0-9_-]{1,64})/vehicles/([A-Za-z0-9_-]{1,64})/(telemetry|events)$");
    private static final Pattern VERSION_1 = Pattern.compile("^1\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$");
    private static final Pattern CODE = Pattern.compile("^[A-Z][A-Z0-9_]*$");
    private static final Set<String> SEVERITIES = Set.of("INFO", "WARNING", "CRITICAL");

    private final JsonMapper json = JsonMapper.builder().build();
    private final String fleetId;

    /** Reads only the messages of this fleet (alocar.telemetry.mqtt.fleet-id). */
    public TelemetryMessageReader(String fleetId) {
        this.fleetId = fleetId;
    }

    /** Throws {@link InvalidTelemetryMessageException} for a message outside the contract. */
    public TelemetryMessage read(String topic, byte[] payload) {
        Matcher matcher = TOPIC.matcher(topic);
        if (!matcher.matches() || !matcher.group(1).equals(fleetId)) {
            throw invalid("Topic outside the contract or of another fleet: " + topic);
        }
        String vehicleId = matcher.group(2);
        boolean telemetry = matcher.group(3).equals("telemetry");
        JsonNode message = parse(payload);
        String version = text(message, "schemaVersion");
        if (!VERSION_1.matcher(version).matches()) {
            throw invalid("Contract version not supported: " + version);
        }
        if (!text(message, "type").equals(telemetry ? "telemetry" : "event")) {
            throw invalid("Message type does not match the topic " + topic);
        }
        if (!text(message, "fleetId").equals(fleetId) || !text(message, "vehicleId").equals(vehicleId)) {
            throw invalid("Fleet or vehicle of the message does not match the topic " + topic);
        }
        Instant timestamp = timestamp(text(message, "timestamp"));
        JsonNode data = message.get("data");
        if (data == null || !data.isObject()) {
            throw invalid("Message without data");
        }
        return telemetry ? reading(vehicleId, timestamp, data) : event(vehicleId, timestamp, data);
    }

    private TelemetryMessage reading(String vehicleId, Instant recordedAt, JsonNode data) {
        JsonNode position = data.get("position");
        Double latitude = null;
        Double longitude = null;
        if (position != null && !position.isNull()) {
            latitude = number(position, "lat");
            longitude = number(position, "lon");
            if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
                throw invalid("Position outside the Earth: " + latitude + ", " + longitude);
            }
        } else if (hubId(data) == null) {
            return new Ignored("Neither position nor hub");
        }
        Double speedKmh = null;
        JsonNode speed = data.get("speedKmh");
        if (speed != null && !speed.isNull()) {
            if (!speed.isNumber() || speed.doubleValue() < 0) {
                throw invalid("Invalid speed: " + speed);
            }
            speedKmh = speed.doubleValue();
        }
        return new Reading(vehicleId, recordedAt, latitude, longitude, speedKmh, dockedAt(data));
    }

    /** US04: the hub where the vehicle is locked, by the id the fleet gives to it; null if it is not in one. */
    private static String dockedAt(JsonNode data) {
        JsonNode lockState = data.get("lockState");
        boolean locked = lockState != null && lockState.isString() && lockState.stringValue().equals("locked");
        return locked ? hubId(data) : null;
    }

    private static String hubId(JsonNode data) {
        JsonNode hubId = data.get("hubId");
        return hubId != null && hubId.isString() ? hubId.stringValue() : null;
    }

    private TelemetryMessage event(String vehicleId, Instant detectedAt, JsonNode data) {
        String eventType = text(data, "eventType");
        if (!eventType.equals("FAULT_RAISED")) {
            // FAULT_CLEARED does not close the ticket: the technician does (BR11). New types of a newer
            // minor version are ignored, as the contract asks.
            return new Ignored(eventType);
        }
        String faultCode = text(data, "faultCode");
        String severity = text(data, "severity");
        if (!CODE.matcher(faultCode).matches() || !SEVERITIES.contains(severity)) {
            throw invalid("Invalid fault code or severity: " + faultCode + ", " + severity);
        }
        JsonNode description = data.get("description");
        String text = description != null && description.isString() ? description.stringValue() : null;
        return new FaultRaised(vehicleId, detectedAt, faultCode, severity, text);
    }

    private JsonNode parse(byte[] payload) {
        try {
            JsonNode message = json.readTree(payload);
            if (message == null || !message.isObject()) {
                throw invalid("The message is not a JSON object");
            }
            return message;
        } catch (JacksonException e) {
            throw invalid("The message is not JSON: " + e.getOriginalMessage());
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isString()) {
            throw invalid("Missing text field " + field);
        }
        return value.stringValue();
    }

    private static double number(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isNumber()) {
            throw invalid("Missing number field " + field);
        }
        return value.doubleValue();
    }

    /** The contract's timestamps are in UTC and end in Z. */
    private static Instant timestamp(String value) {
        if (!value.endsWith("Z")) {
            throw invalid("Timestamp not in UTC: " + value);
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            throw invalid("Invalid timestamp: " + value);
        }
    }

    private static InvalidTelemetryMessageException invalid(String message) {
        return new InvalidTelemetryMessageException(message);
    }
}
