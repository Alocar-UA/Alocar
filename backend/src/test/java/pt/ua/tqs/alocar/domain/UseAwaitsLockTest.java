package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** US04 (BR7): while the scooter reports it is not locked at its hub, only locking it there ends the use. */
class UseAwaitsLockTest {

    private static final Instant START = Instant.parse("2026-11-23T08:35:00Z");
    private static final Instant AWAY = Instant.parse("2026-11-23T09:00:00Z");

    private final Use use =
            new Use(null, new Scooter("TR-001", new Hub("Hub Bloco A", "A", 8), ScooterStatus.IN_USE), START, 60, 300);

    @Test
    @Requirement("SCRUM-92")
    void aScooterThatNeverSentASignalDoesNotAwaitTheLock() {
        assertThat(use.hasLeftHub()).isFalse();
        assertThat(use.awaitsLockAt(AWAY)).isFalse();
    }

    @Test
    @Requirement("SCRUM-92")
    void awaitsTheLockUntilOneMinuteWithoutSignal() {
        use.seenAwayFromHub(AWAY);

        assertThat(use.hasLeftHub()).isTrue();
        assertThat(use.awaitsLockAt(AWAY)).isTrue();
        assertThat(use.awaitsLockAt(AWAY.plusSeconds(60))).isTrue();
        assertThat(use.awaitsLockAt(AWAY.plusSeconds(61))).isFalse();
    }

    @Test
    @Requirement("SCRUM-92")
    void anEndedUseDoesNotAwaitTheLock() {
        use.seenAwayFromHub(AWAY);
        use.end(AWAY.plusSeconds(5), 0);

        assertThat(use.awaitsLockAt(AWAY.plusSeconds(5))).isFalse();
    }
}
