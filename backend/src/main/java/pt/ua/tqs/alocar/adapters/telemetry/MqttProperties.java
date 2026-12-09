package pt.ua.tqs.alocar.adapters.telemetry;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * SCRUM-362: the MQTT broker the telemetry comes from (alocar.telemetry.mqtt.*).
 *
 * @param enabled whether the backend connects to the broker at all (off in the tests)
 * @param url broker address, e.g. tcp://mqtt:1883 (env MQTT_URL)
 * @param fleetId the fleet of the topics fleet/{fleetId}/vehicles/+/...
 * @param clientId the backend's MQTT client id
 * @param retryDelay wait before trying again when the broker cannot be reached
 */
@ConfigurationProperties(prefix = "alocar.telemetry.mqtt")
public record MqttProperties(boolean enabled, String url, String fleetId, String clientId, Duration retryDelay) {}
