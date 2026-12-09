package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.GeoPoint;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.Role;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.ScooterTransfer;
import pt.ua.tqs.alocar.domain.ScooterTransferRepository;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/** UC8 / US11: the franchisee registers hubs and scooters and transfers scooters within the city. */
@ExtendWith(MockitoExtension.class)
class FleetServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T10:00:00Z");
    private static final long RIA_NOVA_SUBFLEET = 10L;
    private static final long RIA_NOVA_HUB = 100L;
    private static final long JARDIM_HUB = 200L;
    private static final long FAROL_HUB = 300L;
    private static final long SCOOTER = 1000L;

    @Mock
    private FranchiseRepository franchiseRepository;

    @Mock
    private SubfleetRepository subfleetRepository;

    @Mock
    private HubRepository hubRepository;

    @Mock
    private ScooterRepository scooterRepository;

    @Mock
    private ScooterTransferRepository transferRepository;

    private FleetService service;

    private final Franchise valeDaRia = new Franchise("Vale da Ria");
    private final Subfleet riaNova = new Subfleet(valeDaRia, "Residência Ria Nova");
    private final Hub riaNovaHub = new Hub("Hub Ria Nova", "Entrada", 4, riaNova, null, null);
    private final Hub jardimHub =
            new Hub("Hub Jardim", "Entrada", 2, new Subfleet(valeDaRia, "Condomínio Jardim do Rio"), null, null);
    private final Hub farolHub = new Hub(
            "Hub Farol", "Entrada", 4, new Subfleet(new Franchise("Porto Sereno"), "Residência Farol Azul"), null, null);

    @BeforeEach
    void setUp() {
        service = new FleetService(
                franchiseRepository,
                subfleetRepository,
                hubRepository,
                scooterRepository,
                transferRepository,
                Clock.fixed(NOW, ZoneId.of("Europe/Lisbon")));
        lenient().when(subfleetRepository.findById(RIA_NOVA_SUBFLEET)).thenReturn(Optional.of(riaNova));
        lenient().when(franchiseRepository.findByIdForUpdate(any())).thenReturn(Optional.of(valeDaRia));
        lenient().when(hubRepository.save(any(Hub.class))).thenAnswer(call -> call.getArgument(0));
        lenient().when(scooterRepository.save(any(Scooter.class))).thenAnswer(call -> call.getArgument(0));
        lenient().when(scooterRepository.saveAndFlush(any(Scooter.class))).thenAnswer(call -> call.getArgument(0));
        lenient().when(transferRepository.save(any(ScooterTransfer.class))).thenAnswer(call -> call.getArgument(0));
        lenient().when(hubRepository.findByIdForUpdate(RIA_NOVA_HUB)).thenReturn(Optional.of(riaNovaHub));
        lenient().when(hubRepository.findByIdForUpdate(JARDIM_HUB)).thenReturn(Optional.of(jardimHub));
        lenient().when(hubRepository.findByIdForUpdate(FAROL_HUB)).thenReturn(Optional.of(farolHub));
    }

    @Test
    @Requirement("SCRUM-99")
    void registeredHubBelongsToTheSubfleetAndIsAlwaysOpen() {
        Hub hub = service.registerHub(RIA_NOVA_SUBFLEET, " Hub Central ", "Bloco C", 6);

        assertThat(hub.getName()).isEqualTo("Hub Central");
        assertThat(hub.getSubfleet()).isSameAs(riaNova);
        assertThat(hub.getCapacity()).isEqualTo(6);
        assertThat(hub.isAlwaysOpen()).isTrue();
        verify(franchiseRepository).findByIdForUpdate(any());
        verify(hubRepository).save(hub);
    }

    /** US12: a hub registered with its place goes on the map, and possible thefts are checked around it. */
    @Test
    @Requirement({"SCRUM-99", "SCRUM-100"})
    void aHubRegisteredWithItsPlaceIsOnTheMap() {
        Hub hub = service.registerHub(RIA_NOVA_SUBFLEET, "Hub Central", "Bloco C", 6, new GeoPoint(40.6310, -8.6590));

        assertThat(hub.location()).contains(new GeoPoint(40.6310, -8.6590));
    }

    @Test
    @Requirement("SCRUM-99")
    void aHubRegisteredWithoutAPlaceIsNotOnTheMap() {
        assertThat(service.registerHub(RIA_NOVA_SUBFLEET, "Hub Central", "Bloco C", 6).location()).isEmpty();
    }

    @Test
    @Requirement("SCRUM-99")
    void hubNameAlreadyUsedInTheFranchiseIsRefused() {
        when(hubRepository.existsBySubfleetFranchiseIdAndNameIgnoreCase(any(), any())).thenReturn(true);

        assertThatThrownBy(() -> service.registerHub(RIA_NOVA_SUBFLEET, "Hub Central", "Bloco C", 6))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("rule")
                .isEqualTo(FleetService.HUB_NAME_TAKEN);
        verify(hubRepository, never()).save(any());
    }

    @Test
    @Requirement("SCRUM-99")
    void hubInAnUnknownSubfleetIsRefused() {
        when(subfleetRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.registerHub(99L, "Hub Central", "Bloco C", 6))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @Requirement("SCRUM-99")
    void hubWithNegativeCapacityIsRefused() {
        assertThatThrownBy(() -> service.registerHub(RIA_NOVA_SUBFLEET, "Hub Central", "Bloco C", -1))
                .isInstanceOf(IllegalArgumentException.class);
        verify(hubRepository, never()).save(any());
    }

    @Test
    @Requirement("SCRUM-99")
    void newScooterIsAvailableAtTheHubWithAGeneratedCode() {
        when(scooterRepository.countByHubIdAndStatusNot(RIA_NOVA_HUB, ScooterStatus.RETIRED)).thenReturn(3L);
        when(scooterRepository.nextCodeNumber()).thenReturn(7L);

        Scooter scooter = service.registerScooter(RIA_NOVA_HUB);

        assertThat(scooter.getCode()).isEqualTo("TR-007");
        assertThat(scooter.getHub()).isSameAs(riaNovaHub);
        assertThat(scooter.isAvailable()).isTrue();
    }

    @Test
    @Requirement("SCRUM-99")
    void codesBeyond999KeepEveryDigit() {
        when(scooterRepository.countByHubIdAndStatusNot(RIA_NOVA_HUB, ScooterStatus.RETIRED)).thenReturn(0L);
        when(scooterRepository.nextCodeNumber()).thenReturn(1234L);

        assertThat(service.registerScooter(RIA_NOVA_HUB).getCode()).isEqualTo("TR-1234");
    }

    @Test
    @Requirement("SCRUM-99")
    void fullHubGetsNoNewScooter() {
        when(scooterRepository.countByHubIdAndStatusNot(RIA_NOVA_HUB, ScooterStatus.RETIRED)).thenReturn(4L);

        assertThatThrownBy(() -> service.registerScooter(RIA_NOVA_HUB))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("rule")
                .isEqualTo(FleetService.HUB_FULL);
        verify(scooterRepository, never()).save(any());
    }

    @Test
    @Requirement("SCRUM-99")
    void scooterForAnUnknownHubIsRefused() {
        when(hubRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.registerScooter(99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @Requirement("SCRUM-99")
    void br1TransferToAnotherSubfleetOfTheCityIsSavedAtTheCurrentTime() {
        Scooter scooter = scooterAt(riaNovaHub, ScooterStatus.AVAILABLE);
        when(scooterRepository.countByHubIdAndStatusNot(JARDIM_HUB, ScooterStatus.RETIRED)).thenReturn(1L);

        ScooterTransfer transfer = service.transfer(SCOOTER, JARDIM_HUB);

        assertThat(scooter.getHub()).isSameAs(jardimHub);
        assertThat(transfer.getFromHub()).isSameAs(riaNovaHub);
        assertThat(transfer.getToHub()).isSameAs(jardimHub);
        assertThat(transfer.getTransferredAt()).isEqualTo(NOW);
        verify(scooterRepository).saveAndFlush(scooter);
        verify(transferRepository).save(transfer);
    }

    /** A pick-up or another transfer changed the scooter between reading and saving it. */
    @Test
    @Requirement("SCRUM-99")
    void transferThatLosesARaceForTheScooterIsRefusedAsNotAvailable() {
        Scooter scooter = scooterAt(riaNovaHub, ScooterStatus.AVAILABLE);
        when(scooterRepository.countByHubIdAndStatusNot(JARDIM_HUB, ScooterStatus.RETIRED)).thenReturn(0L);
        when(scooterRepository.saveAndFlush(scooter))
                .thenThrow(new ObjectOptimisticLockingFailureException(Scooter.class, SCOOTER));

        assertThatThrownBy(() -> service.transfer(SCOOTER, JARDIM_HUB))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("mudou de estado")
                .extracting("rule")
                .isEqualTo(FleetService.SCOOTER_NOT_AVAILABLE);
        verify(transferRepository, never()).save(any());
    }

    @Test
    @Requirement("SCRUM-99")
    void br1TransferToAnotherCityIsRefused() {
        Scooter scooter = scooterAt(riaNovaHub, ScooterStatus.AVAILABLE);

        assertRefused(() -> service.transfer(SCOOTER, FAROL_HUB), "BR1");
        assertThat(scooter.getHub()).isSameAs(riaNovaHub);
    }

    @Test
    @Requirement("SCRUM-99")
    void scooterThatIsNotAvailableIsNotTransferred() {
        scooterAt(riaNovaHub, ScooterStatus.MAINTENANCE);

        assertRefused(() -> service.transfer(SCOOTER, JARDIM_HUB), FleetService.SCOOTER_NOT_AVAILABLE);
    }

    @Test
    @Requirement("SCRUM-99")
    void scooterIsNotTransferredToItsOwnHub() {
        scooterAt(riaNovaHub, ScooterStatus.AVAILABLE);

        assertRefused(() -> service.transfer(SCOOTER, RIA_NOVA_HUB), FleetService.SAME_HUB);
    }

    @Test
    @Requirement("SCRUM-99")
    void scooterIsNotTransferredToAFullHub() {
        scooterAt(riaNovaHub, ScooterStatus.AVAILABLE);
        when(scooterRepository.countByHubIdAndStatusNot(JARDIM_HUB, ScooterStatus.RETIRED)).thenReturn(2L);

        assertRefused(() -> service.transfer(SCOOTER, JARDIM_HUB), FleetService.HUB_FULL);
    }

    @Test
    @Requirement("SCRUM-99")
    void transferOfAnUnknownScooterOrToAnUnknownHubIsRefused() {
        when(scooterRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.transfer(99L, JARDIM_HUB)).isInstanceOf(NotFoundException.class);

        scooterAt(riaNovaHub, ScooterStatus.AVAILABLE);
        when(hubRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.transfer(SCOOTER, 99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @Requirement("SCRUM-99")
    void transfersOfAnUnknownScooterAreRefused() {
        when(scooterRepository.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> service.transfers(99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @Requirement("SCRUM-99")
    void hubsOfAnUnknownFranchiseOrSubfleetAreRefused() {
        when(franchiseRepository.existsById(99L)).thenReturn(false);
        when(subfleetRepository.existsById(98L)).thenReturn(false);

        assertThatThrownBy(() -> service.hubsOfFranchise(99L)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.hubsOfSubfleet(98L)).isInstanceOf(NotFoundException.class);
    }

    /** BR12: the franchisor sees the whole network, a franchisee only their own franchise. */
    @Test
    @Requirement("SCRUM-104")
    void franchisorListsAllFranchisesAndFranchiseeOnlyTheirs() {
        Franchise portoSereno = new Franchise("Porto Sereno");
        when(franchiseRepository.findAllByOrderByCityAsc()).thenReturn(List.of(portoSereno, valeDaRia));
        when(franchiseRepository.findById(7L)).thenReturn(Optional.of(valeDaRia));

        assertThat(service.franchises(new Caller(1L, Role.FRANCHISOR, null, null, null)))
                .containsExactly(portoSereno, valeDaRia);
        assertThat(service.franchises(new Caller(2L, Role.FRANCHISEE, null, null, 7L)))
                .containsExactly(valeDaRia);
    }

    @Test
    @Requirement("SCRUM-104")
    void otherRolesOrAFranchiseeWithoutFranchiseListNoFranchises() {
        assertThat(service.franchises(new Caller(2L, Role.FRANCHISEE, null, null, null))).isEmpty();
        assertThat(service.franchises(new Caller(3L, Role.MANAGER, null, 5L, null))).isEmpty();
        assertThat(service.franchises(new Caller(4L, Role.RESIDENT, 9L, null, null))).isEmpty();
        verify(franchiseRepository, never()).findAllByOrderByCityAsc();
    }

    private Scooter scooterAt(Hub hub, ScooterStatus status) {
        Scooter scooter = new Scooter("TR-007", hub, status);
        when(scooterRepository.findById(SCOOTER)).thenReturn(Optional.of(scooter));
        return scooter;
    }

    private void assertRefused(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String rule) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessRuleException.class)
                .extracting("rule")
                .isEqualTo(rule);
        verify(transferRepository, never()).save(any());
    }
}
