package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * US12 (BR10): an available scooter that leaves its hub may have been stolen; it comes back (recovered)
 * or is given up as lost and leaves the fleet. Neither can be picked up or transferred (BR3).
 */
class ScooterTheftTest {

    private final Hub hub = new Hub("Hub Bloco A", "A", 8);

    @Test
    @Requirement("SCRUM-100")
    void anAvailableScooterAwayFromItsHubMayHaveBeenStolen() {
        Scooter scooter = new Scooter("TR-006", hub, ScooterStatus.AVAILABLE);

        scooter.flagPossibleTheft();

        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.POSSIBLE_THEFT);
        assertThat(scooter.isAvailable()).isFalse();
        assertThatThrownBy(scooter::pickUp).isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @EnumSource(value = ScooterStatus.class, names = "AVAILABLE", mode = EnumSource.Mode.EXCLUDE)
    @Requirement("SCRUM-100")
    void onlyAnAvailableScooterIsFlagged(ScooterStatus status) {
        Scooter scooter = new Scooter("TR-006", hub, status);

        assertThatThrownBy(scooter::flagPossibleTheft).isInstanceOf(IllegalStateException.class);
        assertThat(scooter.getStatus()).isEqualTo(status);
    }

    @Test
    @Requirement("SCRUM-100")
    void aRecoveredScooterIsAvailableAgain() {
        Scooter scooter = new Scooter("TR-006", hub, ScooterStatus.POSSIBLE_THEFT);

        scooter.recover();

        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.AVAILABLE);
    }

    @Test
    @Requirement("SCRUM-100")
    void aLostScooterIsRetired() {
        Scooter scooter = new Scooter("TR-006", hub, ScooterStatus.POSSIBLE_THEFT);

        scooter.retire();

        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.RETIRED);
        assertThatThrownBy(scooter::pickUp).isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @EnumSource(value = ScooterStatus.class, names = "POSSIBLE_THEFT", mode = EnumSource.Mode.EXCLUDE)
    @Requirement("SCRUM-100")
    void onlyAScooterThatMayHaveBeenStolenIsRecoveredOrRetired(ScooterStatus status) {
        Scooter scooter = new Scooter("TR-006", hub, status);

        assertThatThrownBy(scooter::recover).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(scooter::retire).isInstanceOf(IllegalStateException.class);
        assertThat(scooter.getStatus()).isEqualTo(status);
    }

    /** US12: the resident never returned the scooter; the franchisee gives it up as lost. */
    @Test
    @Requirement("SCRUM-100")
    void aScooterThatWasNotReturnedIsDeclaredLost() {
        Scooter scooter = new Scooter("TR-006", hub, ScooterStatus.IN_USE);

        scooter.declareLost();

        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.RETIRED);
    }

    @ParameterizedTest
    @EnumSource(value = ScooterStatus.class, names = "IN_USE", mode = EnumSource.Mode.EXCLUDE)
    @Requirement("SCRUM-100")
    void onlyAScooterInUseIsDeclaredLost(ScooterStatus status) {
        Scooter scooter = new Scooter("TR-006", hub, status);

        assertThatThrownBy(scooter::declareLost).isInstanceOf(IllegalStateException.class);
        assertThat(scooter.getStatus()).isEqualTo(status);
    }

    /** US12: the resident returned the lost scooter intact within the waiver window. */
    @Test
    @Requirement("SCRUM-100")
    void aLostScooterReturnedIntactIsAvailableAgain() {
        Scooter scooter = new Scooter("TR-006", hub, ScooterStatus.RETIRED);

        scooter.returnFound();

        assertThat(scooter.getStatus()).isEqualTo(ScooterStatus.AVAILABLE);
    }

    @ParameterizedTest
    @EnumSource(value = ScooterStatus.class, names = "RETIRED", mode = EnumSource.Mode.EXCLUDE)
    @Requirement("SCRUM-100")
    void onlyARetiredScooterIsFound(ScooterStatus status) {
        Scooter scooter = new Scooter("TR-006", hub, status);

        assertThatThrownBy(scooter::returnFound).isInstanceOf(IllegalStateException.class);
    }
}
