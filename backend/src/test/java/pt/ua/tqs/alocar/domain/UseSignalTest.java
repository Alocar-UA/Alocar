package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** US04 (BR7): what the readings of the scooter mean for its use, from the unlock to the lock at its hub. */
class UseSignalTest {

    private static final Instant START = Instant.parse("2026-11-23T08:35:00Z");
    private static final Instant LATER = Instant.parse("2026-11-23T09:00:00Z");

    /** The hub where the scooter was locked when it was picked up, and another one, by the fleet's ids. */
    private static final String DOCK = "hub-bloco-a";

    private static final String OTHER_DOCK = "hub-bloco-b";

    @Test
    @Requirement("SCRUM-92")
    void stillLockedAtItsHubAfterThePickUpItHasNotLeft() {
        Use use = pickedUpAt(DOCK);

        assertThat(use.readingReceived(DOCK, LATER)).isFalse();

        assertThat(use.hasLeftHub()).isFalse();
    }

    /** Unlocking is what tells that it left, wherever it is: no distance to the hub is measured. */
    @Test
    @Requirement("SCRUM-92")
    void unlockedItHasLeftItsHub() {
        Use use = pickedUpAt(DOCK);

        assertThat(use.readingReceived(null, LATER)).isFalse();

        assertThat(use.hasLeftHub()).isTrue();
    }

    @Test
    @Requirement("SCRUM-92")
    void lockedAgainAtItsHubItIsReturned() {
        Use use = pickedUpAt(DOCK);
        use.readingReceived(null, LATER);

        assertThat(use.readingReceived(DOCK, LATER.plusSeconds(5))).isTrue();
    }

    @Test
    @Requirement("SCRUM-92")
    void br7LockedAtAnotherHubItIsNotReturned() {
        Use use = pickedUpAt(DOCK);
        use.readingReceived(null, LATER);

        assertThat(use.readingReceived(OTHER_DOCK, LATER.plusSeconds(5))).isFalse();
        assertThat(use.readingReceived(DOCK, LATER.plusSeconds(600))).isTrue();
    }

    /** The readings between the two hubs may be missing, but it cannot be locked at another one without leaving. */
    @Test
    @Requirement("SCRUM-92")
    void lockedAtAnotherHubItHasLeftItsOwn() {
        Use use = pickedUpAt(DOCK);

        assertThat(use.readingReceived(OTHER_DOCK, LATER)).isFalse();

        assertThat(use.hasLeftHub()).isTrue();
        assertThat(use.readingReceived(DOCK, LATER.plusSeconds(600))).isTrue();
    }

    /** A scooter that had sent no reading yet: the first one while it is still locked says which hub it is at. */
    @Test
    @Requirement("SCRUM-92")
    void theHubIsKnownFromTheFirstReadingIfThereWasNoneBeforeThePickUp() {
        Use use = pickedUpAt(null);

        assertThat(use.readingReceived(DOCK, LATER)).isFalse();
        use.readingReceived(null, LATER.plusSeconds(5));

        assertThat(use.readingReceived(OTHER_DOCK, LATER.plusSeconds(10))).isFalse();
        assertThat(use.readingReceived(DOCK, LATER.plusSeconds(15))).isTrue();
    }

    /** Otherwise the use could never end: nobody knows which of the hubs is the right one. */
    @Test
    @Requirement("SCRUM-92")
    void ifTheHubWasNeverKnownTheFirstLockAtAHubReturnsIt() {
        Use use = pickedUpAt(null);
        use.readingReceived(null, LATER);

        assertThat(use.readingReceived(DOCK, LATER.plusSeconds(5))).isTrue();
    }

    @Test
    @Requirement("SCRUM-92")
    void theSignalCountsFromThePickUpAndThenFromEachReading() {
        Use use = pickedUpAt(DOCK);
        assertThat(use.getLastSignalAt()).isEqualTo(START);

        use.readingReceived(DOCK, LATER);

        assertThat(use.getLastSignalAt()).isEqualTo(LATER);
    }

    @Test
    @Requirement("SCRUM-92")
    void aUseEndsForLackOfSignalOnlyIfItIsSaidSo() {
        Use use = pickedUpAt(DOCK);
        assertThat(use.isSignalLost()).isFalse();

        use.signalWasLost();

        assertThat(use.isSignalLost()).isTrue();
    }

    private static Use pickedUpAt(String dock) {
        Scooter scooter = new Scooter("TR-001", new Hub("Hub Bloco A", "A", 8), ScooterStatus.IN_USE);
        ReflectionTestUtils.setField(scooter, "dockedAt", dock);
        return new Use(null, scooter, START, 60, 300);
    }
}
