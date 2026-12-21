package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.domain.AlertPolicy;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.GeoPoint;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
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

    /** The id the fleet gives to the pick-up hub, and to another one. */
    private static final String DOCK = "hub-bloco-a";

    private static final String OTHER_DOCK = "hub-bloco-b";

    @Mock
    private UseRepository useRepository;

    @Mock
    private ScooterRepository scooterRepository;

    @Mock
    private HubRepository hubRepository;

    @Mock
    private UseService uses;

    /** The server's clock: by default it handles each reading at the time the scooter recorded it. */
    private final MutableClock clock = new MutableClock(START, ZoneId.of("Europe/Lisbon"));

    private DockingService docking;
    private Hub hub;
    private Scooter scooter;
    private Use use;

    @BeforeEach
    void setUp() {
        docking = new DockingService(
                useRepository, scooterRepository, hubRepository, uses, new AlertPolicy(35, 50), clock);
        Subfleet acacias = new Subfleet(new Franchise("Vale da Ria"), "Residencial Quinta das Acácias");
        hub = new Hub("Hub Bloco A", "A", 8, acacias, null, null);
        ReflectionTestUtils.setField(hub, "id", 10L);
        hub.locateAt(new GeoPoint(HUB_LAT, HUB_LON));
        scooter = new Scooter("TR-001", hub, ScooterStatus.IN_USE);
        use = new Use(new Resident("Tiago Mendes", "tiago.mendes@exemplo.pt", acacias), scooter, START, 60, 300);
        lenient().when(useRepository.findActiveByScooterCodeForUpdate("TR-001")).thenReturn(Optional.of(use));
    }

    // --- the return ---

    @Test
    @Requirement("SCRUM-92")
    void lockedAtThePickUpHubAfterLeavingItEndsTheUseAtTheTimeOfTheReading() {
        theFleetCallsTheHub(DOCK);
        reading(10, 300, null);

        reading(20, 0, DOCK);

        verify(uses).endByLock(use, minute(20));
    }

    /** In a garage the position may be off, but the scooter says which hub it is locked at. */
    @Test
    @Requirement("SCRUM-92")
    void lockedAtThePickUpHubEndsTheUseEvenIfThePositionIsFartherThan50Meters() {
        theFleetCallsTheHub(DOCK);
        reading(10, 300, null);

        reading(20, 60, DOCK);

        verify(uses).endByLock(use, minute(20));
    }

    @Test
    @Requirement("SCRUM-92")
    void br7LockedAtAnotherHubDoesNotEndTheUseEvenIfItIsNear() {
        theFleetCallsTheHub(DOCK);
        reading(10, 300, null);

        reading(20, 30, OTHER_DOCK);

        verify(uses, never()).endByLock(any(), any());
        assertThat(use.awaitsLockAt(minute(20))).isTrue();
    }

    @Test
    @Requirement("SCRUM-92")
    void notLockedInTheHubDoesNotEndTheUse() {
        theFleetCallsTheHub(DOCK);
        reading(10, 300, null);

        reading(20, 0, null);

        verify(uses, never()).endByLock(any(), any());
        assertThat(use.awaitsLockAt(minute(20))).isTrue();
    }

    // --- a hub whose id in the fleet is not known yet: only the position can tell ---

    @Test
    @Requirement("SCRUM-92")
    void aHubWithoutFleetIdConfirmsTheLockByThePosition() {
        reading(10, 300, null);

        reading(20, 49, DOCK);

        verify(uses).endByLock(use, minute(20));
    }

    /** It may be this hub with a wrong position, so the resident must be able to return it in the app. */
    @Test
    @Requirement("SCRUM-92")
    void lockedFartherThan50MetersInAHubNobodyKnowsBringsTheButtonBackAfterOneMinute() {
        reading(10, 300, null);

        for (int minute = 11; minute <= 60; minute++) {
            reading(minute, 51, DOCK);
        }

        verify(uses, never()).endByLock(any(), any());
        assertThat(use.awaitsLockAt(minute(11))).isTrue();
        assertThat(use.awaitsLockAt(minute(12))).isFalse();
    }

    // --- leaving the hub ---

    @Test
    @Requirement("SCRUM-92")
    void aScooterThatHasNotLeftItsHubYetKeepsTheUseGoing() {
        // Right after the pick-up the simulator still reports it locked at the hub.
        reading(1, 0, DOCK);

        verify(uses, never()).endByLock(any(), any());
        assertThat(use.hasLeftHub()).isFalse();
        verify(hubRepository).learnFleetHubId(10L, DOCK);
    }

    /** One wrong position must not end a use that was just paid. */
    @Test
    @Requirement("SCRUM-92")
    void aWrongPositionWhileLockedAtTheHubDoesNotCountAsLeavingIt() {
        reading(1, 0, DOCK);
        reading(2, 55, DOCK);
        reading(3, 0, DOCK);

        verify(uses, never()).endByLock(any(), any());
        assertThat(use.hasLeftHub()).isFalse();
    }

    @Test
    @Requirement("SCRUM-92")
    void unlockedButStillAtTheHubHasNotLeftIt() {
        reading(1, 50, null);
        assertThat(use.hasLeftHub()).isFalse();

        reading(2, 51, null);
        assertThat(use.hasLeftHub()).isTrue();
    }

    @Test
    @Requirement("SCRUM-92")
    void aReadingFromBeforeThePickUpIsIgnored() {
        reading(0, 300, null);

        assertThat(use.hasLeftHub()).isFalse();
    }

    // --- clocks ---

    @Test
    @Requirement("SCRUM-92")
    void aScooterClockThatRunsAheadDoesNotAddDelay() {
        reading(10, 300, null);
        clock.setLocal(2026, 11, 23, 8, 55);

        docking.onReading("TR-001", minute(50), at(0), DOCK);

        verify(uses).endByLock(use, minute(20));
    }

    /** The minute without signal counts on the server's clock, so the button stays hidden during the ride. */
    @Test
    @Requirement("SCRUM-92")
    void aScooterClockThatRunsBehindDoesNotLookLikeALostSignal() {
        clock.setLocal(2026, 11, 23, 8, 55);

        docking.onReading("TR-001", minute(20).minusSeconds(90), at(2000), null);

        assertThat(use.awaitsLockAt(minute(20))).isTrue();
    }

    @Test
    @Requirement("SCRUM-92")
    void aHubWithoutLocationCannotConfirmTheLock() {
        hub.locateAt(null);

        reading(10, 300, null);
        reading(20, 0, DOCK);

        verify(uses, never()).endByLock(any(), any());
        assertThat(use.awaitsLockAt(minute(10))).isFalse();
    }

    // --- the id of the hub in the fleet ---

    @Test
    @Requirement("SCRUM-92")
    void aScooterParkedAtItsHubTeachesTheIdTheFleetGivesToIt() {
        noUse();

        reading(1, 50, DOCK);

        verify(hubRepository).learnFleetHubId(10L, DOCK);
    }

    @Test
    @Requirement("SCRUM-92")
    void aScooterParkedFarFromItsHubTeachesNothing() {
        noUse();

        reading(1, 51, DOCK);

        verify(hubRepository, never()).learnFleetHubId(anyLong(), any());
    }

    @Test
    @Requirement("SCRUM-92")
    void anIdAlreadyKnownIsNotLearnedAgain() {
        noUse();
        theFleetCallsTheHub(DOCK);

        reading(1, 0, OTHER_DOCK);

        verify(hubRepository, never()).learnFleetHubId(anyLong(), any());
    }

    private void noUse() {
        when(useRepository.findActiveByScooterCodeForUpdate("TR-001")).thenReturn(Optional.empty());
        when(scooterRepository.findByCode("TR-001")).thenReturn(Optional.of(scooter));
    }

    private void theFleetCallsTheHub(String fleetHubId) {
        ReflectionTestUtils.setField(hub, "fleetHubId", fleetHubId);
    }

    /** A reading some minutes after the pick-up, some metres north of the hub, locked at that hub of the fleet. */
    private void reading(int minutes, double metersAway, String dockedAt) {
        clock.setLocal(2026, 11, 23, 8 + (35 + minutes) / 60, (35 + minutes) % 60);
        docking.onReading("TR-001", minute(minutes), at(metersAway), dockedAt);
    }

    private static Instant minute(int minutes) {
        return START.plusSeconds(minutes * 60L);
    }

    private static GeoPoint at(double metersAway) {
        // A hair less, so 50 m is not 50.0000001 m on the sphere.
        return new GeoPoint(HUB_LAT + (metersAway - 0.01) * METER, HUB_LON);
    }
}
