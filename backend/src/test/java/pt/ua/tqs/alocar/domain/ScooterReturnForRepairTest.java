package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** SCRUM-362 / BR11: a scooter that got a ticket during a use goes to maintenance when returned. */
class ScooterReturnForRepairTest {

    private final Hub hub = new Hub("Hub Bloco A", "A", 8);

    @Test
    @Requirement("SCRUM-101")
    void aScooterInUseReturnedForRepairGoesToMaintenance() {
        Scooter scooter = new Scooter("TR-004", hub, ScooterStatus.IN_USE);

        scooter.giveBackForRepair();

        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.MAINTENANCE);
        assertThat(scooter.isAvailable()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = ScooterStatus.class, names = "IN_USE", mode = EnumSource.Mode.EXCLUDE)
    @Requirement("SCRUM-101")
    void onlyAScooterInUseIsReturned(ScooterStatus status) {
        Scooter scooter = new Scooter("TR-004", hub, status);

        assertThatThrownBy(scooter::giveBackForRepair).isInstanceOf(IllegalStateException.class);
        assertThat(scooter.getStatus()).isEqualTo(status);
    }
}
