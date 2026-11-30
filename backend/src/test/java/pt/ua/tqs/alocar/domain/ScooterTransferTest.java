package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** US11 (UC8): the franchisee moves a scooter to a hub of another subfleet of the same city (BR1). */
class ScooterTransferTest {

    private static final Instant NOW = Instant.parse("2026-11-30T10:00:00Z");

    private final Franchise valeDaRia = new Franchise("Vale da Ria");
    private final Hub riaNova = hub("Hub Ria Nova", new Subfleet(valeDaRia, "Residência Ria Nova"));
    private final Hub jardim = hub("Hub Jardim", new Subfleet(valeDaRia, "Condomínio Jardim do Rio"));
    private final Hub farol =
            hub("Hub Farol", new Subfleet(new Franchise("Porto Sereno"), "Residência Farol Azul"));

    @Test
    @Requirement("SCRUM-99")
    void br1AvailableScooterMovesToAHubOfAnotherSubfleetOfTheSameCity() {
        Scooter scooter = new Scooter("TR-007", riaNova, ScooterStatus.AVAILABLE);

        ScooterTransfer transfer = scooter.transferTo(jardim, NOW);

        assertThat(scooter.getHub()).isSameAs(jardim);
        assertThat(scooter.isAvailable()).isTrue();
        assertThat(transfer.getScooter()).isSameAs(scooter);
        assertThat(transfer.getFromHub()).isSameAs(riaNova);
        assertThat(transfer.getToHub()).isSameAs(jardim);
        assertThat(transfer.getTransferredAt()).isEqualTo(NOW);
    }

    @Test
    @Requirement("SCRUM-99")
    void br1HubOfAnotherCityIsRefusedAndTheScooterStays() {
        Scooter scooter = new Scooter("TR-007", riaNova, ScooterStatus.AVAILABLE);

        assertThatThrownBy(() -> scooter.transferTo(farol, NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThat(scooter.getHub()).isSameAs(riaNova);
    }

    @Test
    @Requirement("SCRUM-99")
    void scooterInUseOrInMaintenanceCannotBeTransferred() {
        Scooter inUse = new Scooter("TR-007", riaNova, ScooterStatus.IN_USE);
        Scooter inMaintenance = new Scooter("TR-008", riaNova, ScooterStatus.MAINTENANCE);

        assertThatThrownBy(() -> inUse.transferTo(jardim, NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> inMaintenance.transferTo(jardim, NOW)).isInstanceOf(IllegalStateException.class);
        assertThat(inUse.getHub()).isSameAs(riaNova);
        assertThat(inMaintenance.getHub()).isSameAs(riaNova);
    }

    @Test
    @Requirement("SCRUM-99")
    void scooterCannotBeTransferredToItsOwnHub() {
        Scooter scooter = new Scooter("TR-007", riaNova, ScooterStatus.AVAILABLE);

        assertThatThrownBy(() -> scooter.transferTo(riaNova, NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    private static Hub hub(String name, Subfleet subfleet) {
        return new Hub(name, "Entrada", 4, subfleet, null, null);
    }
}
