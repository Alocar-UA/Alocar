package pt.ua.tqs.alocar.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

/**
 * UC7 / US15: the days the indicators cover, from {@code from} to {@code to}, both included. In time it
 * goes from the midnight that starts the first day to the midnight after the last day, in the city's
 * time zone.
 */
public record ReportPeriod(LocalDate from, LocalDate to) {

    public ReportPeriod {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        if (to.isBefore(from)) {
            throw new InvalidPeriodException("A data de fim não pode ser anterior à data de início");
        }
    }

    /**
     * The period asked for, where a missing last day is today and a missing first day is the first day
     * of the last day's month: without dates, the month so far.
     */
    public static ReportPeriod of(LocalDate from, LocalDate to, LocalDate today) {
        LocalDate last = to != null ? to : today;
        LocalDate first = from != null ? from : last.withDayOfMonth(1);
        return new ReportPeriod(first, last);
    }

    /** The first instant of the period (included). */
    public Instant start(ZoneId zone) {
        return from.atStartOfDay(zone).toInstant();
    }

    /** The first instant after the period (excluded). */
    public Instant end(ZoneId zone) {
        return to.plusDays(1).atStartOfDay(zone).toInstant();
    }
}
