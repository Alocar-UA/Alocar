package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.Test;

class HubTest {

    @Test
    @Requirement("SCRUM-99")
    void hubWithZeroCapacityIsAllowed() {
        assertThat(new Hub("Hub Bloco C", "C", 0).getCapacity()).isZero();
    }

    @Test
    @Requirement("SCRUM-99")
    void hubWithNegativeCapacityIsRejected() {
        assertThatThrownBy(() -> new Hub("Hub Bloco C", "C", -1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @Requirement("SCRUM-99")
    void hubWithCapacity6HasRoomFor5ScootersButNotFor6() {
        Hub hub = new Hub("Hub Bloco C", "C", 6);

        assertThat(hub.hasRoomFor(5)).isTrue();
        assertThat(hub.hasRoomFor(6)).isFalse();
    }

    @Test
    @Requirement("SCRUM-99")
    void capacityGoesUpTo50Scooters() {
        assertThat(new Hub("Hub Garagem", "Garagem", 50).getCapacity()).isEqualTo(50);
        assertThatThrownBy(() -> new Hub("Hub Garagem", "Garagem", 51))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("50");
    }

    @Test
    @Requirement("SCRUM-99")
    void hubWithZeroCapacityHasNoRoom() {
        assertThat(new Hub("Hub Bloco C", "C", 0).hasRoomFor(0)).isFalse();
    }

    @Test
    @Requirement("SCRUM-99")
    void br1HubsOfTwoSubfleetsOfTheSameCityAreInTheSameFranchise() {
        Franchise valeDaRia = new Franchise("Vale da Ria");
        Hub riaNova = hubOf(new Subfleet(valeDaRia, "Residência Ria Nova"));
        Hub jardim = hubOf(new Subfleet(valeDaRia, "Condomínio Jardim do Rio"));

        assertThat(riaNova.isInSameFranchiseAs(jardim)).isTrue();
    }

    @Test
    @Requirement("SCRUM-99")
    void br1HubOfAnotherCityIsNotInTheSameFranchise() {
        Hub riaNova = hubOf(new Subfleet(new Franchise("Vale da Ria"), "Residência Ria Nova"));
        Hub farol = hubOf(new Subfleet(new Franchise("Porto Sereno"), "Residência Farol Azul"));

        assertThat(riaNova.isInSameFranchiseAs(farol)).isFalse();
    }

    @Test
    @Requirement("SCRUM-99")
    void newHubIsAlwaysOpen() {
        Hub hub = hubOf(new Subfleet(new Franchise("Vale da Ria"), "Residência Ria Nova"));

        assertThat(hub.isAlwaysOpen()).isTrue();
    }

    private static Hub hubOf(Subfleet subfleet) {
        return new Hub("Hub " + subfleet.getName(), "Entrada", 4, subfleet, null, null);
    }
}
