package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import pt.ua.tqs.alocar.MutableClock;

/** US04 (BR7): since when the app hears the fleet, so its own silence is not taken for a scooter's. */
class FleetSignalTest {

    private static final Instant START = Instant.parse("2026-11-23T09:00:00Z");

    private final MutableClock clock = new MutableClock(START, ZoneOffset.UTC);
    /** With a limit of 5 minutes, more than 1 minute without any reading is a silence of the whole fleet. */
    private final FleetSignal signal = new FleetSignal(Duration.ofMinutes(5), clock);

    @Test
    @Requirement("SCRUM-92")
    void nothingIsHeardBeforeTheFirstReading() {
        assertThat(signal.hearingSince()).isEmpty();
    }

    @Test
    @Requirement("SCRUM-92")
    void theFleetIsHeardSinceTheFirstReadingWhileTheOthersFollow() {
        signal.heard();
        clock.advanceSeconds(60);
        signal.heard();
        clock.advanceSeconds(60);

        assertThat(signal.hearingSince()).contains(START);
    }

    @Test
    @Requirement("SCRUM-92")
    void afterMoreThanAMinuteWithoutReadingsTheFleetIsNotHeard() {
        signal.heard();
        clock.advanceSeconds(61);

        assertThat(signal.hearingSince()).isEmpty();
    }

    /** When the readings come back the count starts over, so every scooter has time to be heard again. */
    @Test
    @Requirement("SCRUM-92")
    void afterASilenceTheCountStartsOver() {
        signal.heard();
        clock.advanceSeconds(61);
        signal.heard();

        assertThat(signal.hearingSince()).contains(START.plusSeconds(61));
    }

    @Test
    @Requirement("SCRUM-92")
    void ifTheClockIsSetBackTheCountStartsOver() {
        clock.advanceSeconds(3600);
        signal.heard();
        clock.advanceSeconds(-3600);
        signal.heard();

        assertThat(signal.hearingSince()).contains(START);
    }
}
