package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/**
 * US12 (BR10): an alert is open until the franchisee deals with it. A speeding alert is dismissed or
 * becomes a maintenance ticket; a theft alert ends with the scooter recovered or lost.
 */
class ScooterAlertTest {

    private static final Instant OPENED = Instant.parse("2026-12-08T10:00:00Z");
    private static final Instant LATER = OPENED.plusSeconds(600);
    private static final GeoPoint WHERE = new GeoPoint(40.6420, -8.6560);

    private final Scooter scooter = new Scooter("TR-006", new Hub("Hub Bloco A", "A", 8), ScooterStatus.AVAILABLE);

    @Test
    @Requirement("SCRUM-100")
    void aSpeedingAlertKeepsWhereAndHowFast() {
        ScooterAlert alert = ScooterAlert.speeding(scooter, WHERE, 36.0, OPENED);

        assertThat(alert.getKind()).isEqualTo(AlertKind.SPEEDING);
        assertThat(alert.getStatus()).isEqualTo(AlertStatus.OPEN);
        assertThat(alert.isOpen()).isTrue();
        assertThat(alert.getScooter()).isSameAs(scooter);
        assertThat(alert.getPosition()).isEqualTo(WHERE);
        assertThat(alert.getSpeedKmh()).isEqualTo(36.0);
        assertThat(alert.getOpenedAt()).isEqualTo(OPENED);
        assertThat(alert.getClosedAt()).isNull();
    }

    @Test
    @Requirement("SCRUM-100")
    void aTheftAlertKeepsWhereTheScooterWasSeen() {
        ScooterAlert alert = ScooterAlert.theft(scooter, WHERE, OPENED);

        assertThat(alert.getKind()).isEqualTo(AlertKind.THEFT);
        assertThat(alert.getPosition()).isEqualTo(WHERE);
        assertThat(alert.getSpeedKmh()).isNull();
    }

    @Test
    @Requirement("SCRUM-100")
    void aSpeedingAlertIsDismissed() {
        ScooterAlert alert = ScooterAlert.speeding(scooter, WHERE, 36.0, OPENED);

        alert.dismiss(LATER);

        assertThat(alert.getStatus()).isEqualTo(AlertStatus.DISMISSED);
        assertThat(alert.isOpen()).isFalse();
        assertThat(alert.getClosedAt()).isEqualTo(LATER);
    }

    @Test
    @Requirement("SCRUM-101")
    void aSpeedingAlertBecomesAMaintenanceTicket() {
        ScooterAlert alert = ScooterAlert.speeding(scooter, WHERE, 36.0, OPENED);
        MaintenanceTicket ticket = MaintenanceTicket.open(
                scooter, "Excesso de velocidade", LATER, new MaintenancePolicy(Duration.ofHours(48)));

        alert.ticketOpened(ticket, LATER);

        assertThat(alert.getStatus()).isEqualTo(AlertStatus.TICKET_OPENED);
        assertThat(alert.getTicket()).isSameAs(ticket);
        assertThat(alert.getClosedAt()).isEqualTo(LATER);
    }

    @Test
    @Requirement("SCRUM-100")
    void aTheftAlertEndsWithTheScooterRecoveredOrLost() {
        ScooterAlert recovered = ScooterAlert.theft(scooter, WHERE, OPENED);
        ScooterAlert lost = ScooterAlert.theft(scooter, WHERE, OPENED);

        recovered.recover(LATER);
        lost.markLost(LATER);

        assertThat(recovered.getStatus()).isEqualTo(AlertStatus.RECOVERED);
        assertThat(lost.getStatus()).isEqualTo(AlertStatus.LOST);
        assertThat(lost.getClosedAt()).isEqualTo(LATER);
    }

    @Test
    @Requirement("SCRUM-100")
    void eachKindHasItsOwnWayOut() {
        ScooterAlert speeding = ScooterAlert.speeding(scooter, WHERE, 36.0, OPENED);
        ScooterAlert theft = ScooterAlert.theft(scooter, WHERE, OPENED);

        assertThatThrownBy(() -> speeding.recover(LATER)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> speeding.markLost(LATER)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> theft.dismiss(LATER)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> theft.ticketOpened(null, LATER)).isInstanceOf(IllegalStateException.class);
        assertThat(speeding.isOpen()).isTrue();
        assertThat(theft.isOpen()).isTrue();
    }

    @Test
    @Requirement("SCRUM-100")
    void aClosedAlertIsNotClosedAgain() {
        ScooterAlert alert = ScooterAlert.speeding(scooter, WHERE, 36.0, OPENED);
        alert.dismiss(LATER);

        assertThatThrownBy(() -> alert.dismiss(LATER)).isInstanceOf(IllegalStateException.class);
        assertThat(alert.getStatus()).isEqualTo(AlertStatus.DISMISSED);
    }

    @Test
    @Requirement("SCRUM-100")
    void anAlertIsNotClosedBeforeItWasOpened() {
        ScooterAlert alert = ScooterAlert.theft(scooter, WHERE, OPENED);

        assertThatThrownBy(() -> alert.recover(OPENED.minusSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(alert.isOpen()).isTrue();
    }
}
