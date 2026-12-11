package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.TestcontainersConfiguration;

/**
 * Full stack test of the metrics endpoint Prometheus scrapes. The actuator runs on its own management
 * port (8081 in the stack, not published on the VM), so the metrics are reachable by Prometheus over the
 * compose network but not through the public API port.
 */
@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {"alocar.test.context=prometheus-endpoint-it", "management.server.port=0"})
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class})
class PrometheusEndpointIT {

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int serverPort;

    @LocalManagementPort
    private int managementPort;

    @Test
    void prometheusEndpointAnswersOnTheManagementPortWithoutAuthentication() throws Exception {
        HttpResponse<String> response = get(managementPort, "/actuator/prometheus");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(type -> assertThat(type)
                .startsWith("text/plain"));
    }

    @Test
    void metricsAreNotServedOnTheApiPort() throws Exception {
        assertThat(managementPort).isNotEqualTo(serverPort);
        HttpResponse<String> response = get(serverPort, "/actuator/prometheus");

        // Refused by the security chain (the endpoint only matches on the management port) or not found.
        assertThat(response.statusCode()).isIn(401, 404);
        assertThat(response.body()).doesNotContain("alocar_uses_active");
    }

    @Test
    void httpRequestsHaveAHistogramWithTheApplicationTagAndTheSlo300msBucket() throws Exception {
        assertThat(get(serverPort, "/v3/api-docs").statusCode()).isEqualTo(200);

        String text = scrape();

        assertThat(text)
                .contains("http_server_requests_seconds_bucket{")
                .contains("application=\"alocar\"")
                .contains("uri=\"/v3/api-docs\"")
                .contains("le=\"0.3\"");
    }

    @Test
    void businessGaugesAreExposed() throws Exception {
        String text = scrape();

        assertThat(text)
                .contains("alocar_uses_active{application=\"alocar\"}")
                .contains("alocar_scooters_available{application=\"alocar\"}");
    }

    /**
     * SLO4: alert detection has a bucket at 10 s, the backend's share of the 15 s (the screen polls every
     * 5 s), so Prometheus and Grafana count the alerts opened in time.
     */
    @Test
    @Requirement("SCRUM-100")
    void alertDetectionHasTheSlo4Bucket() throws Exception {
        assertThat(scrape())
                .contains("alocar_alerts_detection_seconds_bucket{")
                .containsPattern("alocar_alerts_detection_seconds_bucket\\{[^}]*le=\"10\\.0\"");
    }

    /**
     * SLO3: the telemetry delay (from a reading's own time until the backend kept it) has a bucket at 5 s,
     * so Prometheus and Grafana count the readings processed in time.
     */
    @Test
    @Requirement("SCRUM-100")
    void telemetryDelayHasTheSlo3Bucket() throws Exception {
        assertThat(scrape())
                .contains("alocar_telemetry_delay_seconds_bucket{")
                .containsPattern("alocar_telemetry_delay_seconds_bucket\\{[^}]*le=\"5\\.0\"");
    }

    private String scrape() throws IOException, InterruptedException {
        return get(managementPort, "/actuator/prometheus").body();
    }

    private HttpResponse<String> get(int port, String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
