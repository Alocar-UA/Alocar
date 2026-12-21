package pt.ua.tqs.alocar.adapters.telemetry;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.eclipse.paho.mqttv5.client.MqttActionListener;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.MqttSubscription;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

/**
 * SCRUM-362: subscribes to the telemetry and events of the fleet on the MQTT broker and hands every
 * message to {@link TelemetryMessageHandler}; it also publishes what {@link FleetAnnouncer} says. It is the only
 * class that knows MQTT, so another broker client or transport replaces only this adapter.
 *
 * <p>Why Eclipse Paho (MQTT 5) used directly, and not Spring Integration MQTT: the backend needs one
 * subscription to two topics, and Spring Integration's MQTT adapters are built on this same Paho
 * client; they would add the integration framework (channels, message conversion) without anything
 * the backend uses. Paho is also the reference client of the Eclipse MQTT project. Its last release
 * (1.2.5) is from 2020; if that becomes a problem, only this class changes (for example to the HiveMQ
 * client the simulator uses).
 *
 * <p>The application starts without a broker: the first connection is retried every
 * alocar.telemetry.mqtt.retry-delay until it succeeds, and after that Paho reconnects by itself and
 * the subscriptions are made again on every connection. Messages arrive with QoS 1, so a message may
 * come twice; the telemetry service ignores a reading that is not newer than the last one.
 */
public class MqttTelemetryListener implements SmartLifecycle, MqttCallback, FleetAnnouncer.Broker {

    private static final Logger LOG = LoggerFactory.getLogger(MqttTelemetryListener.class);
    private static final int QOS_AT_LEAST_ONCE = 1;

    private final pt.ua.tqs.alocar.adapters.telemetry.MqttProperties mqtt;
    private final TelemetryMessageHandler handler;
    private final Clock clock;
    private final ScheduledExecutorService retries = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "mqtt-telemetry-connect");
        thread.setDaemon(true);
        return thread;
    });
    private volatile MqttAsyncClient client;
    private volatile boolean running;
    /** Null while the backend is not subscribed. */
    private volatile Instant subscribedSince;

    public MqttTelemetryListener(
            pt.ua.tqs.alocar.adapters.telemetry.MqttProperties mqtt, TelemetryMessageHandler handler, Clock clock) {
        this.mqtt = mqtt;
        this.handler = handler;
        this.clock = clock;
    }

    @Override
    public void start() {
        try {
            client = new MqttAsyncClient(mqtt.url(), mqtt.clientId(), new MemoryPersistence());
        } catch (MqttException e) {
            throw new IllegalStateException("Invalid MQTT broker address " + mqtt.url(), e);
        }
        client.setCallback(this);
        running = true;
        retries.execute(this::connect);
    }

    @Override
    public void stop() {
        running = false;
        subscribedSince = null;
        retries.shutdownNow();
        try {
            if (client.isConnected()) {
                client.disconnect().waitForCompletion(TimeUnit.SECONDS.toMillis(2));
            }
            client.close();
        } catch (MqttException e) {
            LOG.debug("MQTT client closed with an error", e);
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /** Whether the backend is connected and subscribed to the fleet's topics. */
    public boolean isSubscribed() {
        return subscribedSince != null;
    }

    /** US04: how long the backend has been listening, so its own silence is not taken for the scooters'. */
    @Override
    public Optional<Instant> connectedSince() {
        return Optional.ofNullable(subscribedSince);
    }

    private void connect() {
        if (!running) {
            return;
        }
        MqttConnectionOptions options = new MqttConnectionOptions();
        options.setAutomaticReconnect(true);
        options.setCleanStart(true);
        options.setConnectionTimeout(10);
        try {
            client.connect(options, null, new MqttActionListener() {
                @Override
                public void onSuccess(IMqttToken token) {
                    // connectComplete subscribes.
                }

                @Override
                public void onFailure(IMqttToken token, Throwable failure) {
                    retryLater(failure);
                }
            });
        } catch (MqttException e) {
            retryLater(e);
        }
    }

    private void retryLater(Throwable failure) {
        if (!running) {
            return;
        }
        LOG.warn("MQTT broker {} not reachable ({}); trying again in {}", mqtt.url(), failure.getMessage(), mqtt.retryDelay());
        retries.schedule(this::connect, mqtt.retryDelay().toMillis(), TimeUnit.MILLISECONDS);
    }

    @Override
    public void connectComplete(boolean reconnect, String serverUri) {
        String prefix = "fleet/" + mqtt.fleetId() + "/vehicles/+/";
        MqttSubscription[] topics = {
            new MqttSubscription(prefix + "telemetry", QOS_AT_LEAST_ONCE),
            new MqttSubscription(prefix + "events", QOS_AT_LEAST_ONCE)
        };
        try {
            client.subscribe(topics, null, new MqttActionListener() {
                @Override
                public void onSuccess(IMqttToken token) {
                    subscribedSince = clock.instant();
                    LOG.info("Receiving the telemetry of fleet {} from {}", mqtt.fleetId(), serverUri);
                }

                @Override
                public void onFailure(IMqttToken token, Throwable failure) {
                    LOG.error("Could not subscribe to the telemetry of fleet {}", mqtt.fleetId(), failure);
                }
            }, (MqttProperties) null);
        } catch (MqttException e) {
            LOG.error("Could not subscribe to the telemetry of fleet {}", mqtt.fleetId(), e);
        }
    }

    @Override
    public boolean publishRetained(String topic, byte[] payload) {
        try {
            client.publish(topic, payload, QOS_AT_LEAST_ONCE, true);
            return true;
        } catch (MqttException e) {
            LOG.warn("Could not publish on {}: {}", topic, e.getMessage());
            return false;
        }
    }

    @Override
    public void messageArrived(String topic, MqttMessage message) {
        handler.handle(topic, message.getPayload());
    }

    @Override
    public void disconnected(MqttDisconnectResponse response) {
        subscribedSince = null;
        LOG.warn("Disconnected from the MQTT broker: {}", response.getReasonString());
    }

    @Override
    public void mqttErrorOccurred(MqttException exception) {
        LOG.warn("MQTT error", exception);
    }

    @Override
    public void deliveryComplete(IMqttToken token) {
        // The assignments are retained and announced again on every connection (FleetAnnouncer).
    }

    @Override
    public void authPacketArrived(int reasonCode, MqttProperties properties) {
        // No enhanced authentication.
    }
}
