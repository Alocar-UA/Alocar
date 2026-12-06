package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * BR3 (hub open to start) and BR5 (use ends within the hub's hours), with the spec's boundary values,
 * and the opening days and hours the residence manager sets (US09).
 */
class HubOpeningHoursTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 23);
    private static final LocalDate FRIDAY = LocalDate.of(2026, 11, 27);
    private static final LocalDate SATURDAY = LocalDate.of(2026, 11, 28);
    private static final LocalDate SUNDAY = LocalDate.of(2026, 11, 29);
    private static final Set<DayOfWeek> WEEKDAYS = EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);

    private final Hub hub = new Hub("Hub Bloco A", "A", 8, null, LocalTime.of(7, 0), LocalTime.of(23, 0));

    @Test
    @Requirement("SCRUM-91")
    void br3StartAt659IsRefusedAndAt700IsAccepted() {
        assertThat(hub.isOpenAt(MONDAY.atTime(6, 59))).isFalse();
        assertThat(hub.isOpenAt(MONDAY.atTime(7, 0))).isTrue();
    }

    @Test
    @Requirement({"SCRUM-91", "SCRUM-97"})
    void hubIsClosedFromClosingTime() {
        assertThat(hub.isOpenAt(MONDAY.atTime(22, 59))).isTrue();
        assertThat(hub.isOpenAt(MONDAY.atTime(23, 0))).isFalse();
    }

    @Test
    @Requirement("SCRUM-91")
    void br5StartAt2200With60MinutesIsAcceptedAnd61IsRefused() {
        LocalDateTime start = LocalDateTime.of(2026, 11, 23, 22, 0);
        assertThat(hub.coversPeriod(start, start.plusMinutes(60))).isTrue();
        assertThat(hub.coversPeriod(start, start.plusMinutes(61))).isFalse();
    }

    @Test
    @Requirement("SCRUM-91")
    void br5UseCannotCrossMidnightAtAHubWithHours() {
        LocalDateTime start = LocalDateTime.of(2026, 11, 23, 8, 0);
        assertThat(hub.coversPeriod(start, start.plusHours(24))).isFalse();
    }

    @Test
    @Requirement({"SCRUM-91", "SCRUM-97"})
    void hubWithoutHoursIsAlwaysOpen() {
        Hub garage = new Hub("Hub Garagem", "Garagem", 12);
        LocalDateTime start = LocalDateTime.of(2026, 11, 23, 23, 30);
        assertThat(garage.isAlwaysOpen()).isTrue();
        assertThat(garage.isOpenAt(SUNDAY.atTime(3, 0))).isTrue();
        assertThat(garage.coversPeriod(start, start.plusHours(2))).isTrue();
    }

    @Test
    @Requirement("SCRUM-97")
    void hoursMustHaveBothEndsAndOpenBeforeClosing() {
        assertThatThrownBy(() -> new Hub("H", "H", 1, null, LocalTime.of(7, 0), null))
                .isInstanceOf(InvalidOpeningHoursException.class);
        assertThatThrownBy(() -> new Hub("H", "H", 1, null, LocalTime.of(23, 0), LocalTime.of(7, 0)))
                .isInstanceOf(InvalidOpeningHoursException.class);
    }

    @Test
    @Requirement("SCRUM-97")
    void hubCreatedWithHoursOpensEveryDay() {
        assertThat(hub.getOpenDays()).containsExactlyInAnyOrder(DayOfWeek.values());
        assertThat(hub.isOpenAt(SUNDAY.atTime(10, 0))).isTrue();
    }

    @Test
    @Requirement("SCRUM-97")
    void br3HubIsClosedOnTheDaysItDoesNotOpen() {
        hub.changeOpeningHours(WEEKDAYS, LocalTime.of(8, 0), LocalTime.of(20, 0));

        assertThat(hub.isOpenAt(FRIDAY.atTime(10, 0))).isTrue();
        assertThat(hub.isOpenAt(SATURDAY.atTime(10, 0))).isFalse();
        assertThat(hub.isOpenAt(SUNDAY.atTime(10, 0))).isFalse();
    }

    @Test
    @Requirement("SCRUM-97")
    void br3NewHoursStartAt759IsRefusedAndAt800IsAccepted() {
        hub.changeOpeningHours(WEEKDAYS, LocalTime.of(8, 0), LocalTime.of(20, 0));

        assertThat(hub.isOpenAt(MONDAY.atTime(7, 59))).isFalse();
        assertThat(hub.isOpenAt(MONDAY.atTime(8, 0))).isTrue();
        assertThat(hub.isOpenAt(MONDAY.atTime(19, 59))).isTrue();
        assertThat(hub.isOpenAt(MONDAY.atTime(20, 0))).isFalse();
    }

    @Test
    @Requirement("SCRUM-97")
    void br5NewClosingTimeAt1900With60MinutesIsAcceptedAnd61IsRefused() {
        hub.changeOpeningHours(WEEKDAYS, LocalTime.of(8, 0), LocalTime.of(20, 0));
        LocalDateTime start = FRIDAY.atTime(19, 0);

        assertThat(hub.coversPeriod(start, start.plusMinutes(60))).isTrue();
        assertThat(hub.coversPeriod(start, start.plusMinutes(61))).isFalse();
    }

    @Test
    @Requirement("SCRUM-97")
    void br5NoUseStartsOnADayTheHubIsClosed() {
        hub.changeOpeningHours(WEEKDAYS, LocalTime.of(8, 0), LocalTime.of(20, 0));
        LocalDateTime start = SATURDAY.atTime(10, 0);

        assertThat(hub.coversPeriod(start, start.plusMinutes(30))).isFalse();
    }

    @Test
    @Requirement("SCRUM-97")
    void hubWithoutHoursOnSomeDaysIsOpenAllDayOnThoseDaysOnly() {
        hub.changeOpeningHours(WEEKDAYS, null, null);

        assertThat(hub.isAlwaysOpen()).isFalse();
        assertThat(hub.isOpenAt(MONDAY.atTime(0, 0))).isTrue();
        assertThat(hub.isOpenAt(FRIDAY.atTime(23, 59))).isTrue();
        assertThat(hub.isOpenAt(SATURDAY.atTime(0, 0))).isFalse();
    }

    @Test
    @Requirement("SCRUM-97")
    void br5AllDayHubUseEndingAtMidnightBeforeAClosedDayIsAcceptedOneMinuteLaterIsRefused() {
        hub.changeOpeningHours(WEEKDAYS, null, null);
        LocalDateTime start = FRIDAY.atTime(23, 0);

        assertThat(hub.coversPeriod(start, start.plusMinutes(60))).isTrue();
        assertThat(hub.coversPeriod(start, start.plusMinutes(61))).isFalse();
    }

    @Test
    @Requirement("SCRUM-97")
    void br5AllDayHubUseCanCrossMidnightIntoAnotherOpenDay() {
        hub.changeOpeningHours(WEEKDAYS, null, null);
        LocalDateTime start = MONDAY.atTime(23, 0);

        assertThat(hub.coversPeriod(start, start.plusHours(3))).isTrue();
    }

    @Test
    @Requirement("SCRUM-97")
    void allDaysWithoutHoursIsAlwaysOpen() {
        hub.changeOpeningHours(EnumSet.allOf(DayOfWeek.class), null, null);

        assertThat(hub.isAlwaysOpen()).isTrue();
        assertThat(hub.getOpeningTime()).isNull();
        assertThat(hub.getClosingTime()).isNull();
    }

    @Test
    @Requirement("SCRUM-97")
    void hoursMustBeInBlocksOf15Minutes() {
        assertThatThrownBy(() -> hub.changeOpeningHours(WEEKDAYS, LocalTime.of(7, 10), LocalTime.of(20, 0)))
                .isInstanceOf(InvalidOpeningHoursException.class);
        assertThatThrownBy(() -> hub.changeOpeningHours(WEEKDAYS, LocalTime.of(8, 0), LocalTime.of(19, 50)))
                .isInstanceOf(InvalidOpeningHoursException.class);
        assertThatThrownBy(() -> hub.changeOpeningHours(WEEKDAYS, LocalTime.of(8, 0, 30), LocalTime.of(20, 0)))
                .isInstanceOf(InvalidOpeningHoursException.class);

        hub.changeOpeningHours(WEEKDAYS, LocalTime.of(7, 15), LocalTime.of(19, 45));
        assertThat(hub.getOpeningTime()).isEqualTo(LocalTime.of(7, 15));
        assertThat(hub.getClosingTime()).isEqualTo(LocalTime.of(19, 45));
    }

    @Test
    @Requirement("SCRUM-97")
    void invalidNewHoursAreRefusedAndTheOldOnesKept() {
        assertThatThrownBy(() -> hub.changeOpeningHours(EnumSet.noneOf(DayOfWeek.class), LocalTime.of(8, 0),
                        LocalTime.of(20, 0)))
                .isInstanceOf(InvalidOpeningHoursException.class);
        assertThatThrownBy(() -> hub.changeOpeningHours(null, LocalTime.of(8, 0), LocalTime.of(20, 0)))
                .isInstanceOf(InvalidOpeningHoursException.class);
        assertThatThrownBy(() -> hub.changeOpeningHours(WEEKDAYS, LocalTime.of(8, 0), null))
                .isInstanceOf(InvalidOpeningHoursException.class);
        assertThatThrownBy(() -> hub.changeOpeningHours(WEEKDAYS, LocalTime.of(20, 0), LocalTime.of(8, 0)))
                .isInstanceOf(InvalidOpeningHoursException.class);
        assertThatThrownBy(() -> hub.changeOpeningHours(WEEKDAYS, LocalTime.of(8, 0), LocalTime.of(8, 0)))
                .isInstanceOf(InvalidOpeningHoursException.class);

        assertThat(hub.getOpenDays()).containsExactlyInAnyOrder(DayOfWeek.values());
        assertThat(hub.getOpeningTime()).isEqualTo(LocalTime.of(7, 0));
        assertThat(hub.getClosingTime()).isEqualTo(LocalTime.of(23, 0));
    }

    @Test
    @Requirement("SCRUM-97")
    void hubCreatedWithHoursOutsideTheBlocksIsRefused() {
        assertThatThrownBy(() -> new Hub("H", "H", 1, null, LocalTime.of(7, 5), LocalTime.of(23, 0)))
                .isInstanceOf(InvalidOpeningHoursException.class);
    }
}
