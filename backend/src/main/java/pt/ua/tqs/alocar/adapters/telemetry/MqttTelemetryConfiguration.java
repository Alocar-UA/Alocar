package pt.ua.tqs.alocar.adapters.telemetry;

import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pt.ua.tqs.alocar.application.DockingService;
import pt.ua.tqs.alocar.application.FleetService;
import pt.ua.tqs.alocar.application.TelemetryService;

/** SCRUM-362: the telemetry adapter, only when alocar.telemetry.mqtt.enabled is true. */
@Configuration
@EnableConfigurationProperties(MqttProperties.class)
@ConditionalOnBooleanProperty("alocar.telemetry.mqtt.enabled")
public class MqttTelemetryConfiguration {

    @Bean
    TelemetryMessageHandler telemetryMessageHandler(
            MqttProperties mqtt, TelemetryService telemetry, DockingService docking) {
        return new TelemetryMessageHandler(new TelemetryMessageReader(mqtt.fleetId()), telemetry, docking);
    }

    @Bean
    MqttTelemetryListener mqttTelemetryListener(MqttProperties mqtt, TelemetryMessageHandler handler, Clock clock) {
        return new MqttTelemetryListener(mqtt, handler, clock);
    }

    @Bean
    FleetAnnouncer fleetAnnouncer(FleetService fleet, MqttTelemetryListener broker, MqttProperties mqtt, Clock clock) {
        return new FleetAnnouncer(fleet, broker, mqtt.fleetId(), clock);
    }
}
