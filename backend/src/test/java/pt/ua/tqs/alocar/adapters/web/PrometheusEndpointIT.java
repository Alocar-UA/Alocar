package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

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
        assertThat(get(serverPort, "/actuator/prometheus").statusCode()).isEqualTo(404);
    }

    @Test
    void httpRequestsHaveAHistogramWithTheApplicationTagAndTheSlo300msBucket() throws Exception {
        assertThat(get(serverPort, "/api/v1/hubs").statusCode()).isEqualTo(200);

        String text = scrape();

        assertThat(text)
                .contains("http_server_requests_seconds_bucket{")
                .contains("application=\"alocar\"")
                .contains("uri=\"/api/v1/hubs\"")
                .contains("le=\"0.3\"");
    }

    @Test
    void businessGaugesAreExposed() throws Exception {
        String text = scrape();

        assertThat(text)
                .contains("alocar_uses_active{application=\"alocar\"}")
                .contains("alocar_scooters_available{application=\"alocar\"}");
    }

    private String scrape() throws IOException, InterruptedException {
        return get(managementPort, "/actuator/prometheus").body();
    }

    private HttpResponse<String> get(int port, String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
