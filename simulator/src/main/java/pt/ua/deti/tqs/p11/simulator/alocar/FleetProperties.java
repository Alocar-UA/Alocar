package pt.ua.deti.tqs.p11.simulator.alocar;

import java.time.Duration;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Alocar: SIMULATOR_FLEET_FOLLOW, SIMULATOR_FLEET_RIDE and SIMULATOR_FLEET_EXCEPT.
 *
 * @param follow whether to simulate the scooters the app announces instead of the scenario's
 * @param ride how long a scooter is out when a resident picks it up in the app
 * @param except scooters left to another simulator, separated by commas
 */
@ConfigurationProperties("simulator.fleet")
public record FleetProperties(
    @DefaultValue("false") boolean follow,
    @DefaultValue("60s") Duration ride,
    @DefaultValue Set<String> except) {}
