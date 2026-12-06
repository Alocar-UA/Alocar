package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;

/**
 * UC6: a new schedule does not affect uses in progress, but the resident is warned when the hub now
 * closes before the use's expected end.
 */
class UseHubHoursWarningTest {

    private static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");

    private final Hub hub = new Hub("Hub Bloco A", "A", 8, null, LocalTime.of(7, 0), LocalTime.of(23, 0));

    /** Picked up on Monday 23 November at 18:00 for 240 minutes: expected back at 22:00. */
    private final Use use =
            new Use(null, new Scooter("TR-001", hub, ScooterStatus.IN_USE), mondayAt(18, 0), 240, 1200);

    @Test
    @Requirement("SCRUM-97")
    void newUseHasNoWarning() {
        assertThat(use.hubClosesBeforeExpectedEnd()).isFalse();
    }

    @Test
    @Requirement("SCRUM-97")
    void hubClosingBeforeTheExpectedEndTurnsTheWarningOn() {
        hub.changeOpeningHours(EnumSet.allOf(DayOfWeek.class), LocalTime.of(7, 0), LocalTime.of(20, 0));

        use.reviewHubHours(mondayAt(19, 0), LISBON);

        assertThat(use.hubClosesBeforeExpectedEnd()).isTrue();
    }

    @Test
    @Requirement("SCRUM-97")
    void hubClosingExactlyAtTheExpectedEndGivesNoWarningAndAQuarterEarlierDoes() {
        hub.changeOpeningHours(EnumSet.allOf(DayOfWeek.class), LocalTime.of(7, 0), LocalTime.of(22, 0));
        use.reviewHubHours(mondayAt(19, 0), LISBON);
        assertThat(use.hubClosesBeforeExpectedEnd()).isFalse();

        hub.changeOpeningHours(EnumSet.allOf(DayOfWeek.class), LocalTime.of(7, 0), LocalTime.of(21, 45));
        use.reviewHubHours(mondayAt(19, 0), LISBON);
        assertThat(use.hubClosesBeforeExpectedEnd()).isTrue();
    }

    @Test
    @Requirement("SCRUM-97")
    void hubClosedTodayTurnsTheWarningOn() {
        hub.changeOpeningHours(EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), null, null);

        use.reviewHubHours(mondayAt(19, 0), LISBON);

        assertThat(use.hubClosesBeforeExpectedEnd()).isTrue();
    }

    @Test
    @Requirement("SCRUM-97")
    void warningTurnsOffWhenTheHoursCoverTheUseAgain() {
        hub.changeOpeningHours(EnumSet.allOf(DayOfWeek.class), LocalTime.of(7, 0), LocalTime.of(20, 0));
        use.reviewHubHours(mondayAt(19, 0), LISBON);

        hub.changeOpeningHours(EnumSet.allOf(DayOfWeek.class), LocalTime.of(7, 0), LocalTime.of(23, 0));
        use.reviewHubHours(mondayAt(19, 30), LISBON);

        assertThat(use.hubClosesBeforeExpectedEnd()).isFalse();
    }

    @Test
    @Requirement("SCRUM-97")
    void useAlreadyLateGetsNoWarning() {
        hub.changeOpeningHours(EnumSet.allOf(DayOfWeek.class), LocalTime.of(7, 0), LocalTime.of(20, 0));

        use.reviewHubHours(mondayAt(22, 30), LISBON);

        assertThat(use.hubClosesBeforeExpectedEnd()).isFalse();
    }

    @Test
    @Requirement("SCRUM-97")
    void endedUseKeepsItsWarningUnchanged() {
        use.end(mondayAt(21, 0), 0);
        hub.changeOpeningHours(EnumSet.allOf(DayOfWeek.class), LocalTime.of(7, 0), LocalTime.of(20, 0));

        use.reviewHubHours(mondayAt(21, 30), LISBON);

        assertThat(use.hubClosesBeforeExpectedEnd()).isFalse();
    }

    @Test
    @Requirement("SCRUM-97")
    void noWarningWhenTheHubIsClosedNowButOpenAgainAtTheExpectedEnd() {
        Use early = new Use(null, new Scooter("TR-002", hub, ScooterStatus.IN_USE), mondayAt(7, 0), 150, 750);
        hub.changeOpeningHours(EnumSet.allOf(DayOfWeek.class), LocalTime.of(9, 0), LocalTime.of(20, 0));

        early.reviewHubHours(mondayAt(8, 50), LISBON);

        assertThat(early.hubClosesBeforeExpectedEnd()).isFalse();
    }

    @Test
    @Requirement("SCRUM-97")
    void warningWhenTheHubOpensOnlyAfterTheExpectedEnd() {
        Use early = new Use(null, new Scooter("TR-002", hub, ScooterStatus.IN_USE), mondayAt(7, 0), 110, 550);
        hub.changeOpeningHours(EnumSet.allOf(DayOfWeek.class), LocalTime.of(9, 0), LocalTime.of(20, 0));

        early.reviewHubHours(mondayAt(8, 0), LISBON);

        assertThat(early.hubClosesBeforeExpectedEnd()).isTrue();
    }

    private static Instant mondayAt(int hour, int minute) {
        return ZonedDateTime.of(2026, 11, 23, hour, minute, 0, 0, LISBON).toInstant();
    }
}
