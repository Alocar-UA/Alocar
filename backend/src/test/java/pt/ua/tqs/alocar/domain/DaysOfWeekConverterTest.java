package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.DayOfWeek;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;

/** The hub's opening days are stored as a 7-bit mask: Monday is bit 0 (1), Sunday is bit 6 (64). */
class DaysOfWeekConverterTest {

    private final DaysOfWeekConverter converter = new DaysOfWeekConverter();

    @Test
    @Requirement("SCRUM-97")
    void everyDayIs127() {
        assertThat(converter.convertToDatabaseColumn(EnumSet.allOf(DayOfWeek.class))).isEqualTo((short) 127);
        assertThat(converter.convertToEntityAttribute((short) 127)).containsExactlyInAnyOrder(DayOfWeek.values());
    }

    @Test
    @Requirement("SCRUM-97")
    void mondayIsBit0AndSundayIsBit6() {
        assertThat(converter.convertToDatabaseColumn(EnumSet.of(DayOfWeek.MONDAY))).isEqualTo((short) 1);
        assertThat(converter.convertToDatabaseColumn(EnumSet.of(DayOfWeek.SUNDAY))).isEqualTo((short) 64);
        assertThat(converter.convertToEntityAttribute((short) 65))
                .containsExactlyInAnyOrder(DayOfWeek.MONDAY, DayOfWeek.SUNDAY);
    }

    @Test
    @Requirement("SCRUM-97")
    void weekdaysRoundTrip() {
        EnumSet<DayOfWeek> weekdays = EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);

        Short mask = converter.convertToDatabaseColumn(weekdays);

        assertThat(mask).isEqualTo((short) 31);
        assertThat(converter.convertToEntityAttribute(mask)).isEqualTo(weekdays);
    }
}
