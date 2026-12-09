package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.Test;

/** US12 (BR10): the distance between two positions, to tell whether a scooter left its hub. */
class GeoPointTest {

    /** One degree of latitude on a sphere of radius 6 371 000 m. */
    private static final double METERS_PER_DEGREE = 6_371_000 * Math.PI / 180;

    private final GeoPoint hub = new GeoPoint(40.6405, -8.6538);

    @Test
    @Requirement("SCRUM-100")
    void aPointIsAtNoDistanceFromItself() {
        assertThat(hub.distanceMetersTo(hub)).isZero();
    }

    @Test
    @Requirement("SCRUM-100")
    void distanceAlongAMeridianIsTheArcOfTheLatitudeDifference() {
        GeoPoint north = new GeoPoint(hub.latitude() + 50.0 / METERS_PER_DEGREE, hub.longitude());

        assertThat(hub.distanceMetersTo(north)).isCloseTo(50.0, within(1e-6));
        assertThat(north.distanceMetersTo(hub)).isCloseTo(50.0, within(1e-6));
    }

    @Test
    @Requirement("SCRUM-100")
    void distanceAlongAParallelShrinksWithTheLatitude() {
        GeoPoint east = new GeoPoint(hub.latitude(), hub.longitude() + 0.001);

        double expected = 0.001 * METERS_PER_DEGREE * Math.cos(Math.toRadians(hub.latitude()));
        assertThat(hub.distanceMetersTo(east)).isCloseTo(expected, within(0.01));
    }

    @Test
    @Requirement("SCRUM-100")
    void positionsOutsideTheEarthAreRefused() {
        assertThatThrownBy(() -> new GeoPoint(90.0001, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GeoPoint(-90.0001, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GeoPoint(0, 180.0001)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GeoPoint(0, -180.0001)).isInstanceOf(IllegalArgumentException.class);
        assertThat(new GeoPoint(90, 180).latitude()).isEqualTo(90);
        assertThat(new GeoPoint(-90, -180).longitude()).isEqualTo(-180);
    }
}
