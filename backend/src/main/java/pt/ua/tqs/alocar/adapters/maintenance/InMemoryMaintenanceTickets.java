package pt.ua.tqs.alocar.adapters.maintenance;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;
import pt.ua.tqs.alocar.application.port.MaintenanceTicket;
import pt.ua.tqs.alocar.application.port.MaintenanceTickets;
import pt.ua.tqs.alocar.domain.Scooter;

/**
 * Keeps the maintenance tickets in memory, one open ticket per scooter.
 *
 * <p>TODO(US13, SCRUM-101): temporary, so US07 works before US13 exists. The tickets (and the
 * fault descriptions) are lost when the application restarts, and nothing closes them yet. Replace
 * this class with a database implementation of {@link MaintenanceTickets} and delete it.
 */
@Component
public class InMemoryMaintenanceTickets implements MaintenanceTickets {

    private final AtomicLong nextId = new AtomicLong(1);
    private final Map<Long, MaintenanceTicket> openByScooter = new ConcurrentHashMap<>();

    @Override
    public MaintenanceTicket open(Scooter scooter, String description, Instant openedAt) {
        MaintenanceTicket ticket =
                new MaintenanceTicket(nextId.getAndIncrement(), scooter.getId(), description, openedAt);
        openByScooter.put(scooter.getId(), ticket);
        return ticket;
    }

    @Override
    public Optional<MaintenanceTicket> findOpenByScooter(long scooterId) {
        return Optional.ofNullable(openByScooter.get(scooterId));
    }
}
