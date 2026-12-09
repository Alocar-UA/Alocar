package pt.ua.tqs.alocar.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

/**
 * The actuator (metrics included) runs on its own port, 8081 unless MANAGEMENT_PORT says otherwise. The
 * stack does not publish it, so only Prometheus, on the compose network, reaches the metrics.
 */
class ManagementPortTest {

    @Test
    void actuatorRunsOnItsOwnPortByDefault() throws Exception {
        Properties properties = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));

        assertThat(properties.getProperty("management.server.port")).isEqualTo("${MANAGEMENT_PORT:8081}");
    }
}
