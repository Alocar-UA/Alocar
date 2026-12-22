package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

/** US04 (BR7): the scooter's lock ends the use, and so does losing its signal for too long. */
@ExtendWith(MockitoExtension.class)
class DockingServiceTest {

    private static final Instant START = Instant.parse("2026-11-23T08:35:00Z");

    /** The id the fleet gives to the pick-up hub, and to another one. */
    private static final String DOCK = "hub-bloco-a";

    private static final String OTHER_DOCK = "hub-bloco-b";

    @Mock
    private UseRepository useRepository;

    @Mock
    private ScooterRepository scooterRepository;

    @Mock
    private UseService uses;

    @Mock
    private MaintenanceService maintenance;

    /** The server's clock: by default it handles each reading at the time the scooter recorded it. */
    private final MutableClock clock = new MutableClock(START, ZoneId.of("Europe/Lisbon"));

    private final FleetSignal fleetSignal = new FleetSignal(Duration.ofMinutes(5), clock);

    private DockingService docking;
    private Use use;

    @BeforeEach
    void setUp() {
        docking = new DockingService(useRepository, scooterRepository, uses, maintenance, fleetSignal, clock);
        Subfleet acacias = new Subfleet(new Franchise("Vale da Ria"), "Residencial Quinta das Acácias");
        // No location on the map: the return needs neither the hub's nor the scooter's position.
        Hub hub = new Hub("Hub Bloco A", "A", 8, acacias, null, null);
        Scooter scooter = new Scooter("TR-001", hub, ScooterStatus.IN_USE);
        ReflectionTestUtils.setField(scooter, "dockedAt", DOCK);
        use = new Use(new Resident("Tiago Mendes", "tiago.mendes@exemplo.pt", acacias), scooter, START, 60, 300);
        lenient().when(useRepository.findActiveByScooterCodeForUpdate("TR-001")).thenReturn(Optional.of(use));
        lenient().when(useRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(use));
    }

    // --- the lock ---

    @Test
    @Requirement("SCRUM-92")
    void lockedAtThePickUpHubAfterLeavingItEndsTheUseAtTheTimeOfTheReading() {
        reading(10, null);

        reading(20, DOCK);

        verify(uses).endByLock(use, minute(20));
    }

    @Test
    @Requirement("SCRUM-92")
    void br7LockedAtAnotherHubDoesNotEndTheUse() {
        reading(10, null);

        reading(20, OTHER_DOCK);

        verify(uses, never()).endByLock(any(), any());
    }

    @Test
    @Requirement("SCRUM-92")
    void aScooterThatHasNotLeftItsHubYetKeepsTheUseGoing() {
        // Right after the pick-up the scooter is still locked at its hub.
        reading(1, DOCK);

        verify(uses, never()).endByLock(any(), any());
    }

    @Test
    @Requirement("SCRUM-92")
    void aReadingFromBeforeThePickUpIsIgnored() {
        reading(0, null);

        assertThat(use.hasLeftHub()).isFalse();
    }

    @Test
    @Requirement("SCRUM-92")
    void aScooterClockThatRunsAheadDoesNotAddDelay() {
        reading(10, null);
        clock.setLocal(2026, 11, 23, 8, 55);

        docking.onReading("TR-001", minute(50), true, DOCK);

        verify(uses).endByLock(use, minute(20));
    }

    /** The scooter remembers the hub it is locked at, so the next pick-up knows where it must come back. */
    @Test
    @Requirement("SCRUM-92")
    void aScooterLockedAtAHubKeepsTheIdTheFleetGivesToIt() {
        when(useRepository.findActiveByScooterCodeForUpdate("TR-001")).thenReturn(Optional.empty());

        reading(1, DOCK);
        reading(2, null);

        verify(scooterRepository).lockedAt("TR-001", DOCK);
        verify(scooterRepository, never()).lockedAt("TR-001", null);
    }

    @Test
    @Requirement("SCRUM-92")
    void lockedWithoutSayingWhereNoHubIsKept() {
        docking.onReading("TR-001", minute(1), true, null);

        verifyNoInteractions(scooterRepository);
        assertThat(use.hasLeftHub()).isFalse();
    }

    /** Unlocked while it is still at the hub: it is not locked there any more. */
    @Test
    @Requirement("SCRUM-92")
    void unlockedAtAHubNoHubIsKept() {
        docking.onReading("TR-001", minute(1), false, DOCK);

        verify(scooterRepository, never()).lockedAt(any(), any());
    }

    /** Transferred and picked up at once: a last reading may still name the hub it was moved from. */
    @Test
    @Requirement("SCRUM-92")
    void theHubTheScooterWasTransferredFromIsNotTheOneItMustComeBackTo() {
        ReflectionTestUtils.setField(use, "pickUpDock", null);
        ReflectionTestUtils.setField(use.getScooter(), "movedFromDock", OTHER_DOCK);

        reading(1, OTHER_DOCK);
        reading(2, DOCK);
        reading(10, null);
        reading(20, DOCK);

        verify(uses).endByLock(use, minute(20));
    }

    // --- the signal ---

    @Test
    @Requirement("SCRUM-92")
    void aReadingOfAnyScooterTellsThatTheFleetIsHeard() {
        docking.onReading("TR-002", minute(0), true, DOCK);

        assertThat(fleetSignal.hearingSince()).contains(START);
    }

    @Test
    @Requirement("SCRUM-92")
    void theSignalCountsOnTheServersClockSoAScooterClockThatRunsBehindDoesNotLookSilent() {
        clock.setLocal(2026, 11, 23, 8, 55);

        docking.onReading("TR-001", minute(10), false, null);

        assertThat(use.getLastSignalAt()).isEqualTo(minute(20));
    }

    @Test
    @Requirement("SCRUM-92")
    void withoutSignalTheUseEndsAndTheFranchiseeGetsATicketForTheScooter() {
        reading(10, null);
        clock.setLocal(2026, 11, 23, 8, 50);

        assertThat(docking.endIfSilentSince(5L, minute(10))).isTrue();

        // The ticket first: a scooter with an open one goes to maintenance when its use ends (BR11).
        InOrder order = inOrder(maintenance, uses);
        order.verify(maintenance)
                .openDetectedFault(
                        "TR-001",
                        "Sem sinal desde 23/11/2026 08:45, durante uma utilização: confirmar onde está a trotinete",
                        minute(10));
        order.verify(uses).endBySignalLoss(use);
    }

    /** A reading that arrived while the job was choosing the uses to end. */
    @Test
    @Requirement("SCRUM-92")
    void aUseWhoseScooterIsHeardAgainMeanwhileGoesOn() {
        reading(10, null);

        assertThat(docking.endIfSilentSince(5L, minute(10).minusSeconds(1))).isFalse();

        verifyNoInteractions(uses, maintenance);
    }

    @Test
    @Requirement("SCRUM-92")
    void aUseThatEndedMeanwhileIsLeftAlone() {
        use.end(minute(5), 0);

        assertThat(docking.endIfSilentSince(5L, minute(60))).isFalse();

        verifyNoInteractions(uses, maintenance);
    }

    /** A reading some minutes after the pick-up; locked at that hub of the fleet, or unlocked. */
    private void reading(int minutes, String dockedAt) {
        clock.setLocal(2026, 11, 23, 8 + (35 + minutes) / 60, (35 + minutes) % 60);
        docking.onReading("TR-001", minute(minutes), dockedAt != null, dockedAt);
    }

    private static Instant minute(int minutes) {
        return START.plusSeconds(minutes * 60L);
    }
}
