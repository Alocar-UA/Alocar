package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class ReportPeriodTest {

    private static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 23);

    @Test
    @Requirement("SCRUM-103")
    void withoutDatesThePeriodGoesFromTheFirstDayOfTheMonthUntilToday() {
        assertThat(ReportPeriod.of(null, null, TODAY)).isEqualTo(new ReportPeriod(LocalDate.of(2026, 11, 1), TODAY));
    }

    @Test
    @Requirement("SCRUM-103")
    void withOnlyTheLastDayThePeriodStartsOnTheFirstDayOfItsMonth() {
        assertThat(ReportPeriod.of(null, LocalDate.of(2026, 10, 31), TODAY))
                .isEqualTo(new ReportPeriod(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)));
    }

    @Test
    @Requirement("SCRUM-103")
    void withOnlyTheFirstDayThePeriodEndsToday() {
        assertThat(ReportPeriod.of(LocalDate.of(2026, 11, 10), null, TODAY))
                .isEqualTo(new ReportPeriod(LocalDate.of(2026, 11, 10), TODAY));
    }

    @Test
    @Requirement("SCRUM-103")
    void aPeriodCanBeASingleDayButCannotEndBeforeItStarts() {
        assertThat(new ReportPeriod(TODAY, TODAY).to()).isEqualTo(TODAY);
        assertThatThrownBy(() -> new ReportPeriod(TODAY, TODAY.minusDays(1)))
                .isInstanceOf(InvalidPeriodException.class)
                .hasMessage("A data de fim não pode ser anterior à data de início");
    }

    @Test
    @Requirement("SCRUM-103")
    void aFirstDayAfterTodayWithoutALastDayIsRefused() {
        assertThatThrownBy(() -> ReportPeriod.of(TODAY.plusDays(1), null, TODAY))
                .isInstanceOf(InvalidPeriodException.class);
    }

    /** From the midnight that starts the first day (included) to the midnight after the last day (excluded). */
    @Test
    @Requirement("SCRUM-103")
    void thePeriodCoversWholeDaysInTheCityTimeZone() {
        ReportPeriod november = new ReportPeriod(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertThat(november.start(LISBON)).isEqualTo(Instant.parse("2026-11-01T00:00:00Z"));
        assertThat(november.end(LISBON)).isEqualTo(Instant.parse("2026-12-01T00:00:00Z"));
    }

    @Test
    @Requirement("SCRUM-103")
    void inSummerTimeADayInLisbonStartsAt23hUtcTheDayBefore() {
        ReportPeriod firstOfOctober = new ReportPeriod(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 1));

        assertThat(firstOfOctober.start(LISBON)).isEqualTo(Instant.parse("2026-09-30T23:00:00Z"));
        assertThat(firstOfOctober.end(LISBON)).isEqualTo(Instant.parse("2026-10-01T23:00:00Z"));
    }

    @Test
    @Requirement("SCRUM-103")
    void theDayTheClocksGoBackLasts25Hours() {
        ReportPeriod clocksGoBack = new ReportPeriod(LocalDate.of(2026, 10, 25), LocalDate.of(2026, 10, 25));

        assertThat(clocksGoBack.start(LISBON)).isEqualTo(Instant.parse("2026-10-24T23:00:00Z"));
        assertThat(clocksGoBack.end(LISBON)).isEqualTo(Instant.parse("2026-10-26T00:00:00Z"));
    }
}
