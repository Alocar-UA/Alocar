package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.tqs.alocar.domain.AlertPolicy;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.GeoPoint;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

/** US04 (BR7): locking the scooter at its pick-up hub, after it left, ends the use. */
@ExtendWith(MockitoExtension.class)
class DockingServiceTest {

    private static final double HUB_LAT = 40.6310;
    private static final double HUB_LON = -8.6590;
    /** One degree of latitude is 111 195 m on the sphere GeoPoint uses. */
    private static final double METER = 1 / 111_195.0;

    private static final Instant START = Instant.parse("2026-11-23T08:35:00Z");
    private static final Instant NOW = Instant.parse("2026-11-23T09:00:00Z");

    @Mock
    private UseRepository useRepository;

    @Mock
    private UseService uses;

    private DockingService docking;
    private Hub hub;
    private Use use;

    @BeforeEach
    void setUp() {
        docking = new DockingService(
                useRepository, uses, new AlertPolicy(35, 50), Clock.fixed(NOW, ZoneId.of("Europe/Lisbon")));
        Subfleet acacias = new Subfleet(new Franchise("Vale da Ria"), "Residencial Quinta das Acácias");
        hub = new Hub("Hub Bloco A", "A", 8, acacias, null, null);
        hub.locateAt(new GeoPoint(HUB_LAT, HUB_LON));
        use = new Use(
                new Resident("Tiago Mendes", "tiago.mendes@exemplo.pt", acacias),
                new Scooter("TR-001", hub, ScooterStatus.IN_USE),
                START,
                60,
                300);
    }

    @Test
    @Requirement("SCRUM-92")
    void lockedAtThePickUpHubAfterLeavingItEndsTheUseAtTheTimeOfTheReading() {
        activeUse();
        reading(10, 300, false);

        reading(20, 0, true);

        verify(uses).endByLock(use, START.plusSeconds(20 * 60));
    }

    @Test
    @Requirement("SCRUM-92")
    void aScooterThatHasNotLeftItsHubYetKeepsTheUseGoing() {
        // Right after the pick-up the simulator still reports it locked at the hub.
        activeUse();

        reading(1, 0, true);

        verify(uses, never()).endByLock(any(), any());
        assertThat(use.awaitsLockAt(START.plusSeconds(60))).isFalse();
    }

    @Test
    @Requirement("SCRUM-92")
    void br7LockedFartherThan50MetersFromThePickUpHubDoesNotEndTheUse() {
        activeUse();
        reading(10, 300, false);

        reading(20, 51, true);
        verify(uses, never()).endByLock(any(), any());
        assertThat(use.awaitsLockAt(START.plusSeconds(20 * 60))).isTrue();

        reading(21, 49, true);
        verify(uses).endByLock(use, START.plusSeconds(21 * 60));
    }

    @Test
    @Requirement("SCRUM-92")
    void atTheHubButNotLockedInItDoesNotEndTheUse() {
        activeUse();
        reading(10, 300, false);

        reading(20, 0, false);

        verify(uses, never()).endByLock(any(), any());
    }

    @Test
    @Requirement("SCRUM-92")
    void aReadingFromBeforeThePickUpIsIgnored() {
        activeUse();

        reading(0, 300, false);

        assertThat(use.awaitsLockAt(START)).isFalse();
    }

    @Test
    @Requirement("SCRUM-92")
    void aScooterClockThatRunsAheadDoesNotAddDelay() {
        activeUse();
        reading(10, 300, false);

        reading(50, 0, true);

        verify(uses).endByLock(use, NOW);
    }

    @Test
    @Requirement("SCRUM-92")
    void aHubWithoutLocationCannotConfirmTheLock() {
        hub.locateAt(null);
        activeUse();

        reading(10, 300, false);
        reading(20, 0, true);

        verify(uses, never()).endByLock(any(), any());
        assertThat(use.awaitsLockAt(START.plusSeconds(10 * 60))).isFalse();
    }

    @Test
    void aScooterThatIsNotInUseIsIgnored() {
        when(useRepository.findActiveByScooterCodeForUpdate("TR-001")).thenReturn(Optional.empty());

        reading(10, 300, false);

        verify(uses, never()).endByLock(any(), eq(NOW));
    }

    private void activeUse() {
        when(useRepository.findActiveByScooterCodeForUpdate("TR-001")).thenReturn(Optional.of(use));
    }

    /** A reading some minutes after the pick-up, some metres north of the hub. */
    private void reading(int minutes, double metersAway, boolean docked) {
        docking.onReading(
                "TR-001", START.plusSeconds(minutes * 60L), new GeoPoint(HUB_LAT + metersAway * METER, HUB_LON), docked);
    }
}
