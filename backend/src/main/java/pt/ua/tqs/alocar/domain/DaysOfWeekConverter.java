package pt.ua.tqs.alocar.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.time.DayOfWeek;
import java.util.EnumSet;
import java.util.Set;

/** Stores a set of days of the week as a 7-bit mask: Monday is bit 0 (1), Sunday is bit 6 (64). */
@Converter
public class DaysOfWeekConverter implements AttributeConverter<Set<DayOfWeek>, Short> {

    @Override
    public Short convertToDatabaseColumn(Set<DayOfWeek> days) {
        if (days == null) {
            return null;
        }
        int mask = 0;
        for (DayOfWeek day : days) {
            mask |= 1 << (day.getValue() - 1);
        }
        return (short) mask;
    }

    @Override
    public Set<DayOfWeek> convertToEntityAttribute(Short mask) {
        if (mask == null) {
            return null;
        }
        EnumSet<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        for (DayOfWeek day : DayOfWeek.values()) {
            if ((mask & (1 << (day.getValue() - 1))) != 0) {
                days.add(day);
            }
        }
        return days;
    }
}
