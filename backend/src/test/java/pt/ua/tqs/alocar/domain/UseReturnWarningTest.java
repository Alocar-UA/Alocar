package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** US05 (UC3): the resident is warned shortly before the chosen time ends, and when it is over. */
class UseReturnWarningTest {

    private static final Duration TEN_MINUTES = Duration.ofMinutes(10);
    private static final Instant START = Instant.parse("2026-11-23T08:35:00Z");

    private final Hub hub = new Hub("Hub Bloco A", "A", 8);

    /** Picked up at 08:35 for 240 minutes, so it ends at 12:35. */
    private Use useEndingAt1235() {
        return new Use(null, new Scooter("TR-001", hub, ScooterStatus.IN_USE), START, 240, 1200);
    }

    private static Instant at(String time) {
        return Instant.parse("2026-11-23T" + time + "Z");
    }

    @Test
    @Requirement("SCRUM-93")
    void noWarningBeforeTenMinutesToTheEnd() {
        assertThat(useEndingAt1235().returnWarningAt(at("12:24:59"), TEN_MINUTES)).isNull();
    }

    @Test
    @Requirement("SCRUM-93")
    void endsSoonFromTenMinutesToTheEnd() {
        Use use = useEndingAt1235();

        assertThat(use.returnWarningAt(at("12:25:00"), TEN_MINUTES)).isEqualTo(ReturnWarning.ENDS_SOON);
        assertThat(use.returnWarningAt(at("12:34:59"), TEN_MINUTES)).isEqualTo(ReturnWarning.ENDS_SOON);
    }

    @Test
    @Requirement("SCRUM-93")
    void lateFromTheExpectedEnd() {
        Use use = useEndingAt1235();

        assertThat(use.returnWarningAt(at("12:35:00"), TEN_MINUTES)).isEqualTo(ReturnWarning.LATE);
        assertThat(use.returnWarningAt(at("13:00:00"), TEN_MINUTES)).isEqualTo(ReturnWarning.LATE);
    }

    @Test
    @Requirement("SCRUM-93")
    void endedUseHasNoWarning() {
        Use use = useEndingAt1235();
        use.end(at("12:30:00"), 0);

        assertThat(use.returnWarningAt(at("12:30:00"), TEN_MINUTES)).isNull();
        assertThat(use.returnWarningAt(at("13:00:00"), TEN_MINUTES)).isNull();
    }

    @Test
    @Requirement("SCRUM-93")
    void shortUseEndsSoonFromTheStart() {
        Use use = new Use(null, new Scooter("TR-001", hub, ScooterStatus.IN_USE), START, 5, 25);

        assertThat(use.returnWarningAt(START, TEN_MINUTES)).isEqualTo(ReturnWarning.ENDS_SOON);
    }
}
