package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.Test;

/** A franchise is one city of the network; its subfleets are created by the franchisee (US10). */
class FranchiseTest {

    @Test
    @Requirement("SCRUM-98")
    void franchiseIsIdentifiedByItsCity() {
        assertThat(new Franchise("Vale da Ria").getCity()).isEqualTo("Vale da Ria");
    }

    @Test
    @Requirement("SCRUM-98")
    void franchiseNeedsACity() {
        assertThatThrownBy(() -> new Franchise(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Franchise(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
