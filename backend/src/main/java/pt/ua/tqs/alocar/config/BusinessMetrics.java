package pt.ua.tqs.alocar.config;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.stereotype.Component;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.UseRepository;

/** Business gauges for Prometheus; each one queries the database every time it is read. */
@Component
public class BusinessMetrics implements MeterBinder {

    private final UseRepository useRepository;
    private final ScooterRepository scooterRepository;

    public BusinessMetrics(UseRepository useRepository, ScooterRepository scooterRepository) {
        this.useRepository = useRepository;
        this.scooterRepository = scooterRepository;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder("alocar.uses.active", useRepository, UseRepository::countByEndedAtIsNull)
                .description("Uses in progress (scooter picked up and not yet returned)")
                .register(registry);
        Gauge.builder("alocar.scooters.available", scooterRepository, repository -> repository.countByStatus(
                        ScooterStatus.AVAILABLE))
                .description("Scooters available to be picked up")
                .register(registry);
    }
}
