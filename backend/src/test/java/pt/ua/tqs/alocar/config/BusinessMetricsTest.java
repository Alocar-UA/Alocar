package pt.ua.tqs.alocar.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.UseRepository;

@ExtendWith(MockitoExtension.class)
class BusinessMetricsTest {

    @Mock
    private UseRepository useRepository;

    @Mock
    private ScooterRepository scooterRepository;

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    @BeforeEach
    void bind() {
        new BusinessMetrics(useRepository, scooterRepository).bindTo(registry);
    }

    @Test
    void activeUsesGaugeReadsTheRepositoryOnEveryRead() {
        when(useRepository.countByEndedAtIsNull()).thenReturn(3L, 5L);

        Gauge gauge = registry.get("alocar.uses.active").gauge();

        assertThat(gauge.value()).isEqualTo(3.0);
        assertThat(gauge.value()).isEqualTo(5.0);
    }

    @Test
    void availableScootersGaugeReadsTheRepositoryOnEveryRead() {
        when(scooterRepository.countByStatus(ScooterStatus.AVAILABLE)).thenReturn(7L, 6L);

        Gauge gauge = registry.get("alocar.scooters.available").gauge();

        assertThat(gauge.value()).isEqualTo(7.0);
        assertThat(gauge.value()).isEqualTo(6.0);
    }

    @Test
    void gaugesHaveDescriptions() {
        assertThat(registry.get("alocar.uses.active").gauge().getId().getDescription())
                .isNotBlank();
        assertThat(registry.get("alocar.scooters.available").gauge().getId().getDescription())
                .isNotBlank();
    }
}
