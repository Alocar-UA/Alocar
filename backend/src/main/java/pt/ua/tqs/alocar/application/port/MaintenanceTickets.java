package pt.ua.tqs.alocar.application.port;

import java.time.Instant;
import java.util.Optional;
import pt.ua.tqs.alocar.domain.Scooter;

/**
 * Where maintenance tickets are kept (UC5 opens them, UC9 handles them).
 *
 * <p>TODO(US13, SCRUM-101): today the only implementation is {@code InMemoryMaintenanceTickets},
 * a stand-in so US07 does not need the ticket table. US13 should implement this port with the
 * ticket entity in the database (with its deadline), delete the in-memory adapter, and keep these
 * two signatures or update {@code FaultService} and its tests if they change.
 */
public interface MaintenanceTickets {

    /** Opens a ticket for a scooter that has just gone to maintenance. */
    MaintenanceTicket open(Scooter scooter, String description, Instant openedAt);

    /** The ticket that keeps the scooter in maintenance, if there is one. */
    Optional<MaintenanceTicket> findOpenByScooter(long scooterId);
}
