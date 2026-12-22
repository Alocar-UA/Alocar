package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.tqs.alocar.domain.UseRepository;

/** US04 (BR7): which uses end because their scooter stopped sending its signal. */
@ExtendWith(MockitoExtension.class)
class LostSignalJobTest {

    private static final Instant NOW = Instant.parse("2026-11-23T09:00:00Z");
    private static final Duration LIMIT = Duration.ofMinutes(5);
    private static final Instant SILENT_SINCE = NOW.minus(LIMIT);

    @Mock
    private UseRepository uses;

    @Mock
    private DockingService docking;

    @Mock
    private FleetSignal fleet;

    @Test
    @Requirement("SCRUM-92")
    void endsTheUsesWithoutSignalForTheWholeLimit() {
        when(fleet.hearingSince()).thenReturn(Optional.of(NOW.minus(Duration.ofHours(1))));
        when(uses.findActiveIdsSilentSince(SILENT_SINCE)).thenReturn(List.of(5L, 6L));
        when(docking.endIfSilentSince(5L, SILENT_SINCE)).thenReturn(true);
        when(docking.endIfSilentSince(6L, SILENT_SINCE)).thenReturn(false);

        assertThat(job().endUsesWithoutSignal()).isEqualTo(1);
    }

    /** One use that cannot end must not keep the others going. */
    @Test
    @Requirement("SCRUM-92")
    void aFailureInOneUseDoesNotStopTheOthers() {
        when(fleet.hearingSince()).thenReturn(Optional.of(SILENT_SINCE));
        when(uses.findActiveIdsSilentSince(SILENT_SINCE)).thenReturn(List.of(5L, 6L));
        when(docking.endIfSilentSince(5L, SILENT_SINCE)).thenThrow(new IllegalStateException("database"));
        when(docking.endIfSilentSince(6L, SILENT_SINCE)).thenReturn(true);

        assertThat(job().endUsesWithoutSignal()).isEqualTo(1);
    }

    /** After a restart or a silence of the whole fleet, every scooter must have had time to be heard again. */
    @Test
    @Requirement("SCRUM-92")
    void endsNothingUntilTheFleetHasBeenHeardForTheWholeLimit() {
        when(fleet.hearingSince()).thenReturn(Optional.of(SILENT_SINCE.plusSeconds(1)));

        assertThat(job().endUsesWithoutSignal()).isZero();

        verifyNoInteractions(uses, docking);
    }

    /** The simulator or the broker stopped, or there is no telemetry: it is not the scooter in use that is silent. */
    @Test
    @Requirement("SCRUM-92")
    void endsNothingWhileNoScooterIsHeard() {
        when(fleet.hearingSince()).thenReturn(Optional.empty());

        assertThat(job().endUsesWithoutSignal()).isZero();

        verifyNoInteractions(uses, docking);
    }

    private LostSignalJob job() {
        return new LostSignalJob(uses, docking, fleet, LIMIT, Clock.fixed(NOW, ZoneOffset.UTC));
    }
}
