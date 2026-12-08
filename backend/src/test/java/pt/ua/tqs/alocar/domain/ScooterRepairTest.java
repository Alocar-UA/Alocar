package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** US13 (UC9, BR11): closing the ticket after the repair makes the scooter available again. */
class ScooterRepairTest {

    private final Hub hub = new Hub("Hub Bloco A", "A", 8);

    @Test
    @Requirement("SCRUM-101")
    void repairedScooterIsAvailableAgain() {
        Scooter scooter = new Scooter("TR-003", hub, ScooterStatus.MAINTENANCE);

        scooter.repair();

        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.AVAILABLE);
        assertThat(scooter.isAvailable()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = ScooterStatus.class, names = "MAINTENANCE", mode = EnumSource.Mode.EXCLUDE)
    @Requirement("SCRUM-101")
    void onlyAScooterInMaintenanceIsRepaired(ScooterStatus status) {
        Scooter scooter = new Scooter("TR-001", hub, status);

        assertThatThrownBy(scooter::repair).isInstanceOf(IllegalStateException.class);
        assertThat(scooter.getStatus()).isEqualTo(status);
    }
}
