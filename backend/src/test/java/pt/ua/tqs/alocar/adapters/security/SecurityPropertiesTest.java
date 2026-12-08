package pt.ua.tqs.alocar.adapters.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/** The app refuses to start without a JWT key of at least 256 bits (RFC 7518 §3.2). */
class SecurityPropertiesTest {

    private static final String KEY_32_BYTES = "k".repeat(32);

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(PropertiesConfiguration.class);

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(SecurityProperties.class)
    static class PropertiesConfiguration {}

    @Test
    void emptyKeyStopsTheStartup() {
        runner.withPropertyValues("alocar.security.jwt-secret=").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .rootCause()
                    .hasMessage("JWT_SECRET tem de ter pelo menos 32 bytes");
        });
    }

    @Test
    void missingKeyStopsTheStartup() {
        runner.run(context -> assertThat(context).hasFailed());
    }

    @Test
    void keyOf31BytesStopsTheStartup() {
        runner.withPropertyValues("alocar.security.jwt-secret=" + "k".repeat(31)).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .rootCause()
                    .hasMessage("JWT_SECRET tem de ter pelo menos 32 bytes");
        });
    }

    @Test
    void keyOf32BytesStartsWithAnEightHourDefaultValidity() {
        runner.withPropertyValues("alocar.security.jwt-secret=" + KEY_32_BYTES).run(context -> {
            assertThat(context).hasNotFailed();
            SecurityProperties properties = context.getBean(SecurityProperties.class);
            assertThat(properties.jwtSecret()).isEqualTo(KEY_32_BYTES);
            assertThat(properties.tokenValidity()).isEqualTo(Duration.ofHours(8));
        });
    }

    @Test
    void keyLengthCountsUtf8BytesNotCharacters() {
        // 16 characters, 32 bytes in UTF-8
        assertThat(new SecurityProperties("é".repeat(16), Duration.ofHours(8)).jwtSecret()).hasSize(16);
        assertThatThrownBy(() -> new SecurityProperties("é".repeat(15), Duration.ofHours(8)))
                .hasMessage("JWT_SECRET tem de ter pelo menos 32 bytes");
    }

    @Test
    void toStringDoesNotRevealTheKey() {
        assertThat(new SecurityProperties(KEY_32_BYTES, Duration.ofHours(8)).toString())
                .doesNotContain(KEY_32_BYTES);
    }
}
