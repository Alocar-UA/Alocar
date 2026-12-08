package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** US13 (UC9): a maintenance ticket has a deadline and is open until the technician closes it. */
class MaintenanceTicketTest {

    private static final Instant OPENED = Instant.parse("2026-11-23T08:35:00Z");

    private final Scooter scooter = new Scooter("TR-001", new Hub("Hub Bloco A", "A", 8), ScooterStatus.MAINTENANCE);
    private final MaintenancePolicy policy = new MaintenancePolicy(Duration.ofHours(48));

    @Test
    @Requirement("SCRUM-101")
    void openTicketHasTheDeadlineOfThePolicy() {
        MaintenanceTicket ticket = MaintenanceTicket.open(scooter, "Travão traseiro não trava", OPENED, policy);

        assertThat(ticket.getScooter()).isSameAs(scooter);
        assertThat(ticket.getDescription()).isEqualTo("Travão traseiro não trava");
        assertThat(ticket.getOpenedAt()).isEqualTo(OPENED);
        assertThat(ticket.getDeadline()).isEqualTo(Instant.parse("2026-11-25T08:35:00Z"));
        assertThat(ticket.isOpen()).isTrue();
        assertThat(ticket.getClosedAt()).isNull();
    }

    @Test
    @Requirement("SCRUM-101")
    void closingRecordsWhenAndEndsTheTicket() {
        MaintenanceTicket ticket = MaintenanceTicket.open(scooter, "Pneu furado", OPENED, policy);
        Instant repaired = OPENED.plus(Duration.ofHours(3));

        ticket.close(repaired);

        assertThat(ticket.isOpen()).isFalse();
        assertThat(ticket.getClosedAt()).isEqualTo(repaired);
    }

    @Test
    @Requirement("SCRUM-101")
    void closedTicketCannotBeClosedAgain() {
        MaintenanceTicket ticket = MaintenanceTicket.open(scooter, "Pneu furado", OPENED, policy);
        ticket.close(OPENED.plusSeconds(60));

        assertThatThrownBy(() -> ticket.close(OPENED.plusSeconds(120))).isInstanceOf(IllegalStateException.class);
        assertThat(ticket.getClosedAt()).isEqualTo(OPENED.plusSeconds(60));
    }

    @Test
    @Requirement("SCRUM-101")
    void ticketIsNotClosedBeforeItWasOpened() {
        MaintenanceTicket ticket = MaintenanceTicket.open(scooter, "Pneu furado", OPENED, policy);

        assertThatThrownBy(() -> ticket.close(OPENED.minusSeconds(1))).isInstanceOf(IllegalArgumentException.class);
        assertThat(ticket.isOpen()).isTrue();
    }
}
