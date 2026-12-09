package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.Test;

/**
 * US12 (BR10, revised): above 35 km/h a scooter is speeding; more than 50 m from its hub an available
 * scooter may have been stolen. Both limits are «proposta» (alocar.telemetry.*).
 */
class AlertPolicyTest {

    private final AlertPolicy policy = new AlertPolicy(35.0, 50.0);

    @Test
    @Requirement("SCRUM-100")
    void br10ExactlyTheLimitIsNotSpeeding() {
        assertThat(policy.isSpeeding(35.0)).isFalse();
        assertThat(policy.isSpeeding(0.0)).isFalse();
    }

    @Test
    @Requirement("SCRUM-100")
    void br10AboveTheLimitIsSpeeding() {
        assertThat(policy.isSpeeding(35.1)).isTrue();
        assertThat(policy.isSpeeding(36.0)).isTrue();
    }

    @Test
    @Requirement("SCRUM-100")
    void aReadingWithoutSpeedIsNotSpeeding() {
        assertThat(policy.isSpeeding(null)).isFalse();
    }

    @Test
    @Requirement("SCRUM-100")
    void br10UpToTheRadiusTheScooterIsAtItsHub() {
        assertThat(policy.isAwayFromHub(50.0)).isFalse();
        assertThat(policy.isAwayFromHub(0.0)).isFalse();
    }

    @Test
    @Requirement("SCRUM-100")
    void br10BeyondTheRadiusTheScooterIsAway() {
        assertThat(policy.isAwayFromHub(50.1)).isTrue();
    }

    @Test
    @Requirement("SCRUM-100")
    void limitsMustBePositive() {
        assertThatThrownBy(() -> new AlertPolicy(0, 50)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AlertPolicy(35, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AlertPolicy(-1, 50)).isInstanceOf(IllegalArgumentException.class);
    }
}
