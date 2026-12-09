package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.Tariff;

/**
 * UC8 / US14: the franchisee sees and sets the tariff of the franchise. US03: the resident sees the
 * tariff of the hub before picking up.
 */
@ExtendWith(MockitoExtension.class)
class TariffServiceTest {

    private static final Tariff NETWORK = new Tariff(5, 20, Duration.ofMinutes(10), 10, 480);

    @Mock
    private FranchiseRepository franchiseRepository;

    @Mock
    private HubRepository hubRepository;

    private final Franchise valeDaRia = new Franchise("Vale da Ria");
    private TariffService service;

    @BeforeEach
    void setUp() {
        service = new TariffService(franchiseRepository, hubRepository, NETWORK);
    }

    @Test
    @Requirement("SCRUM-102")
    void tariffOfAFranchiseThatSetNothingIsTheNetworkTariff() {
        when(franchiseRepository.findById(1L)).thenReturn(Optional.of(valeDaRia));

        assertThat(service.get(1L)).isEqualTo(NETWORK);
    }

    @Test
    @Requirement("SCRUM-102")
    void definedRatesAreTheOnesSeenAfterwards() {
        when(franchiseRepository.findById(1L)).thenReturn(Optional.of(valeDaRia));
        Tariff expected = new Tariff(7, 35, Duration.ofMinutes(10), 10, 480);

        assertThat(service.define(1L, 7, 35)).isEqualTo(expected);
        assertThat(service.get(1L)).isEqualTo(expected);
    }

    @Test
    @Requirement("SCRUM-102")
    void unknownFranchiseIsNotFound() {
        when(franchiseRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(99L)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.define(99L, 7, 35)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @Requirement("SCRUM-91")
    void tariffOfAHubIsTheTariffOfItsFranchise() {
        valeDaRia.defineRates(7, 35);
        when(hubRepository.findById(3L)).thenReturn(Optional.of(hubOf(valeDaRia)));

        assertThat(service.forHub(3L)).isEqualTo(new Tariff(7, 35, Duration.ofMinutes(10), 10, 480));
    }

    @Test
    @Requirement("SCRUM-91")
    void tariffOfAHubWhoseFranchiseSetNothingIsTheNetworkTariff() {
        when(hubRepository.findById(3L)).thenReturn(Optional.of(hubOf(valeDaRia)));

        assertThat(service.forHub(3L)).isEqualTo(NETWORK);
    }

    @Test
    @Requirement("SCRUM-91")
    void hubWithoutSubfleetHasNoTariff() {
        when(hubRepository.findById(3L)).thenReturn(Optional.of(new Hub("Hub solto", "-", 4)));

        assertThatThrownBy(() -> service.forHub(3L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @Requirement("SCRUM-91")
    void unknownHubIsNotFound() {
        when(hubRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.forHub(99L)).isInstanceOf(NotFoundException.class);
    }

    private static Hub hubOf(Franchise franchise) {
        return new Hub("Hub Bloco A", "A", 10, new Subfleet(franchise, "Residencial Quinta das Acácias"), null, null);
    }
}
