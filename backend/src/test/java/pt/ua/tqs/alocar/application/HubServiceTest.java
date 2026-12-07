package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.tqs.alocar.adapters.security.AuthenticatedAccount;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.InvalidOpeningHoursException;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Role;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

@ExtendWith(MockitoExtension.class)
class HubServiceTest {

    @Mock
    private HubRepository hubRepository;

    private static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");
    private static final Set<DayOfWeek> EVERY_DAY = EnumSet.allOf(DayOfWeek.class);

    @Mock
    private ScooterRepository scooterRepository;

    @Mock
    private UseRepository useRepository;

    @Mock
    private ResidentRepository residentRepository;

    private static final AuthenticatedAccount FRANCHISOR =
            new AuthenticatedAccount(1L, Role.FRANCHISOR, null, null, null);

    private HubService hubService;

    @BeforeEach
    void setUp() {
        // Monday 23 November 2026 at 19:00 in Lisbon.
        Clock clock = Clock.fixed(mondayAt(19, 0), LISBON);
        hubService = new HubService(hubRepository, scooterRepository, useRepository, residentRepository, clock);
    }

    @Test
    @Requirement("SCRUM-90")
    void listHubsReturnsHubsOrderedByName() {
        List<Hub> hubs = List.of(new Hub("Hub Bloco A", "A", 8), new Hub("Hub Bloco B", "B", 6));
        when(hubRepository.findAllByOrderByNameAsc()).thenReturn(hubs);

        assertThat(hubService.listHubs(FRANCHISOR)).extracting(Hub::getName).containsExactly("Hub Bloco A", "Hub Bloco B");
    }

    @Test
    @Requirement("SCRUM-90")
    void listHubsReturnsEmptyListWhenThereAreNoHubs() {
        when(hubRepository.findAllByOrderByNameAsc()).thenReturn(List.of());

        assertThat(hubService.listHubs(FRANCHISOR)).isEmpty();
    }

    @Test
    @Requirement("SCRUM-361")
    void managerListsTheHubsOfTheirSubfleetAndFranchiseeThoseOfTheirFranchise() {
        Hub hub = new Hub("Hub Bloco A", "A", 8);
        when(hubRepository.findBySubfleetIdOrderByNameAsc(5L)).thenReturn(List.of(hub));
        when(hubRepository.findBySubfleetFranchiseIdOrderByNameAsc(7L)).thenReturn(List.of(hub));

        assertThat(hubService.listHubs(new AuthenticatedAccount(2L, Role.MANAGER, null, 5L, null)))
                .containsExactly(hub);
        assertThat(hubService.listHubs(new AuthenticatedAccount(3L, Role.FRANCHISEE, null, null, 7L)))
                .containsExactly(hub);
    }

    @Test
    @Requirement("SCRUM-361")
    void residentListsTheHubsOfTheirOwnSubfleet() {
        Subfleet subfleet = org.mockito.Mockito.mock(Subfleet.class);
        when(subfleet.getId()).thenReturn(5L);
        when(residentRepository.findById(9L)).thenReturn(Optional.of(new Resident("Tiago", "t@x.pt", subfleet)));
        Hub hub = new Hub("Hub Bloco A", "A", 8);
        when(hubRepository.findBySubfleetIdOrderByNameAsc(5L)).thenReturn(List.of(hub));

        assertThat(hubService.listHubs(new AuthenticatedAccount(4L, Role.RESIDENT, 9L, null, null)))
                .containsExactly(hub);
    }

    @Test
    @Requirement("SCRUM-361")
    void accountWithoutScopeListsNoHubs() {
        assertThat(hubService.listHubs(new AuthenticatedAccount(2L, Role.MANAGER, null, null, null))).isEmpty();
        assertThat(hubService.listHubs(new AuthenticatedAccount(3L, Role.FRANCHISEE, null, null, null)))
                .isEmpty();
        assertThat(hubService.listHubs(new AuthenticatedAccount(4L, Role.RESIDENT, null, null, null))).isEmpty();
    }

    @Test
    @Requirement("SCRUM-90")
    void countsOnlyAvailableScooters() {
        when(scooterRepository.countByHubIdAndStatus(1L, ScooterStatus.AVAILABLE)).thenReturn(3L);

        assertThat(hubService.countAvailableScooters(1L)).isEqualTo(3);
    }

    @Test
    @Requirement("SCRUM-90")
    void listingScootersOfUnknownHubFails() {
        when(hubRepository.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> hubService.listScooters(99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @Requirement("SCRUM-97")
    void changingTheHoursSavesTheNewScheduleAndWarnsAnActiveUseThatEndsAfterTheNewClosing() {
        Hub hub = new Hub("Hub Bloco A", "A", 8, null, LocalTime.of(7, 0), LocalTime.of(23, 0));
        Use use = activeUseUntil2200(hub);
        when(hubRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(hub));
        when(useRepository.findByHubIdAndEndedAtIsNull(1L)).thenReturn(List.of(use));

        Hub changed = hubService.changeOpeningHours(1L, EVERY_DAY, LocalTime.of(7, 0), LocalTime.of(20, 0));

        assertThat(changed.getClosingTime()).isEqualTo(LocalTime.of(20, 0));
        assertThat(use.hubClosesBeforeExpectedEnd()).isTrue();
    }

    @Test
    @Requirement("SCRUM-97")
    void hoursThatCoverTheActiveUseAgainTurnTheWarningOff() {
        Hub hub = new Hub("Hub Bloco A", "A", 8, null, LocalTime.of(7, 0), LocalTime.of(20, 0));
        Use use = activeUseUntil2200(hub);
        use.reviewHubHours(mondayAt(19, 0), LISBON);
        assertThat(use.hubClosesBeforeExpectedEnd()).isTrue();
        when(hubRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(hub));
        when(useRepository.findByHubIdAndEndedAtIsNull(1L)).thenReturn(List.of(use));

        hubService.changeOpeningHours(1L, EVERY_DAY, LocalTime.of(7, 0), LocalTime.of(23, 0));

        assertThat(use.hubClosesBeforeExpectedEnd()).isFalse();
    }

    @Test
    @Requirement("SCRUM-97")
    void changingTheHoursOfAnUnknownHubFails() {
        when(hubRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> hubService.changeOpeningHours(99L, EVERY_DAY, null, null))
                .isInstanceOf(NotFoundException.class);
        verifyNoInteractions(useRepository);
    }

    @Test
    @Requirement("SCRUM-97")
    void invalidHoursAreRefusedWithoutTouchingTheActiveUses() {
        Hub hub = new Hub("Hub Bloco A", "A", 8, null, LocalTime.of(7, 0), LocalTime.of(23, 0));
        when(hubRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(hub));

        assertThatThrownBy(() -> hubService.changeOpeningHours(1L, EVERY_DAY, LocalTime.of(7, 10), LocalTime.of(20, 0)))
                .isInstanceOf(InvalidOpeningHoursException.class);
        assertThat(hub.getOpeningTime()).isEqualTo(LocalTime.of(7, 0));
        verifyNoInteractions(useRepository);
    }

    /** Picked up on Monday at 18:00 for 240 minutes: expected back at 22:00. */
    private static Use activeUseUntil2200(Hub hub) {
        return new Use(null, new Scooter("TR-001", hub, ScooterStatus.IN_USE), mondayAt(18, 0), 240, 1200);
    }

    private static Instant mondayAt(int hour, int minute) {
        return ZonedDateTime.of(2026, 11, 23, hour, minute, 0, 0, LISBON).toInstant();
    }
}
