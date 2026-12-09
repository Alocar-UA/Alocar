package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** US13 (UC9): the deadline of a maintenance ticket is a fixed time after it was opened. */
class MaintenancePolicyTest {

    @Test
    @Requirement("SCRUM-101")
    void deadlineIsExactlyTheConfiguredTimeAfterOpening() {
        MaintenancePolicy policy = new MaintenancePolicy(Duration.ofHours(48));
        Instant opened = Instant.parse("2026-11-23T08:35:00Z");

        assertThat(policy.deadlineFor(opened)).isEqualTo(Instant.parse("2026-11-25T08:35:00Z"));
    }

    @Test
    @Requirement("SCRUM-101")
    void deadlineMustBeAfterOpening() {
        assertThatThrownBy(() -> new MaintenancePolicy(Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MaintenancePolicy(Duration.ofHours(-1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MaintenancePolicy(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
