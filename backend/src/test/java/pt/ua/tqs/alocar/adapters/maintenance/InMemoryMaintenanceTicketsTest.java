package pt.ua.tqs.alocar.adapters.maintenance;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.application.port.MaintenanceTicket;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterStatus;

/** Temporary ticket store of US07, until US13 (SCRUM-101) keeps the tickets in the database. */
class InMemoryMaintenanceTicketsTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");

    private final InMemoryMaintenanceTickets tickets = new InMemoryMaintenanceTickets();
    private final Hub hub = new Hub("Hub Bloco A", "A", 8);

    @Test
    @Requirement("SCRUM-95")
    void openGivesIncreasingIds() {
        MaintenanceTicket first = tickets.open(scooter(1L), "Pneu furado", NOW);
        MaintenanceTicket second = tickets.open(scooter(2L), "Travão solto", NOW);

        assertThat(first.id()).isPositive();
        assertThat(second.id()).isGreaterThan(first.id());
        assertThat(first).isEqualTo(new MaintenanceTicket(first.id(), 1L, "Pneu furado", NOW));
    }

    @Test
    @Requirement("SCRUM-95")
    void findOpenByScooterReturnsTheTicket() {
        MaintenanceTicket opened = tickets.open(scooter(1L), "Pneu furado", NOW);

        assertThat(tickets.findOpenByScooter(1L)).contains(opened);
    }

    @Test
    @Requirement("SCRUM-95")
    void noTicketForAnotherScooter() {
        tickets.open(scooter(1L), "Pneu furado", NOW);

        assertThat(tickets.findOpenByScooter(2L)).isEmpty();
    }

    private Scooter scooter(long id) {
        Scooter scooter = new Scooter("TR-00" + id, hub, ScooterStatus.MAINTENANCE);
        ReflectionTestUtils.setField(scooter, "id", id);
        return scooter;
    }
}
