package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.Test;

/** US07 (UC5): a reported fault takes an available scooter to maintenance (Product Specs §3.3, BR11). */
class ScooterFaultTest {

    private final Hub hub = new Hub("Hub Bloco A", "A", 8);

    @Test
    @Requirement("SCRUM-95")
    void availableScooterGoesToMaintenance() {
        Scooter scooter = new Scooter("TR-001", hub, ScooterStatus.AVAILABLE);

        scooter.reportFault();

        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.MAINTENANCE);
    }

    @Test
    @Requirement("SCRUM-95")
    void scooterInUseCannotBeReported() {
        Scooter scooter = new Scooter("TR-001", hub, ScooterStatus.IN_USE);

        assertThatThrownBy(scooter::reportFault).isInstanceOf(IllegalStateException.class);
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.IN_USE);
    }

    @Test
    @Requirement("SCRUM-95")
    void scooterInMaintenanceCannotBeReportedAgain() {
        Scooter scooter = new Scooter("TR-003", hub, ScooterStatus.MAINTENANCE);

        assertThatThrownBy(scooter::reportFault).isInstanceOf(IllegalStateException.class);
        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.MAINTENANCE);
    }

    @Test
    @Requirement("SCRUM-95")
    void br11ScooterWithAReportedFaultCannotBePickedUp() {
        Scooter scooter = new Scooter("TR-001", hub, ScooterStatus.AVAILABLE);
        scooter.reportFault();

        assertThat(scooter.isAvailable()).isFalse();
        assertThatThrownBy(scooter::pickUp).isInstanceOf(IllegalStateException.class);
    }
}
