package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.Test;

/** US12 (BR10): a hub may have a position on the map; without one, its scooters raise no theft alert. */
class HubLocationTest {

    @Test
    @Requirement("SCRUM-100")
    void aNewHubHasNoPosition() {
        assertThat(new Hub("Hub Bloco A", "A", 8).location()).isEmpty();
    }

    @Test
    @Requirement("SCRUM-100")
    void aHubIsPlacedAndMovedOnTheMap() {
        Hub hub = new Hub("Hub Bloco A", "A", 8);

        hub.locateAt(new GeoPoint(40.6405, -8.6538));
        assertThat(hub.location()).contains(new GeoPoint(40.6405, -8.6538));

        hub.locateAt(new GeoPoint(40.6410, -8.6540));
        assertThat(hub.location()).contains(new GeoPoint(40.6410, -8.6540));
    }

    @Test
    @Requirement("SCRUM-100")
    void aHubIsTakenOffTheMap() {
        Hub hub = new Hub("Hub Bloco A", "A", 8);
        hub.locateAt(new GeoPoint(40.6405, -8.6538));

        hub.locateAt(null);

        assertThat(hub.location()).isEmpty();
    }
}
