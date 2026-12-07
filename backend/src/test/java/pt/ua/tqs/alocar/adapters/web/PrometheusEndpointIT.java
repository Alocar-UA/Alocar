package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.TestcontainersConfiguration;

/**
 * Full stack test of the metrics endpoint Prometheus scrapes. The endpoint must stay public (no
 * authentication) because Prometheus scrapes it; when Spring Security arrives (PR #42),
 * {@code /actuator/prometheus} must be one of the public paths.
 */
@SpringBootTest(properties = "alocar.test.context=prometheus-endpoint-it")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class})
class PrometheusEndpointIT {

    @Autowired
    private MockMvcTester mvc;

    @Test
    void prometheusEndpointIsPublicAndReturnsText() {
        var result = mvc.get().uri("/actuator/prometheus").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result.getResponse().getContentType()).startsWith("text/plain");
    }

    @Test
    void httpRequestsHaveAHistogramWithTheApplicationTagAndTheSlo300msBucket() throws Exception {
        assertThat(mvc.get().uri("/api/v1/hubs").exchange()).hasStatus(HttpStatus.OK);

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

    private String scrape() throws Exception {
        return mvc.get().uri("/actuator/prometheus").exchange().getResponse().getContentAsString();
    }
}
