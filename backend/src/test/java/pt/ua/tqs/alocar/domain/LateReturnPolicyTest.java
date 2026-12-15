package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/**
 * BR8 cap and US12 (decided by the PO on 13/12/2026): the late fine stops growing at 50 €; a scooter
 * not returned 48 h after the expected end may be declared lost (300 € loss fine); returned intact
 * within 14 days of that, the franchisee may waive the loss fine.
 */
class LateReturnPolicyTest {

    private static final Instant DECLARED = Instant.parse("2026-11-25T12:35:00Z");

    private final LateReturnPolicy policy =
            new LateReturnPolicy(5_000, Duration.ofHours(48), 30_000, Duration.ofDays(14));

    @Test
    @Requirement({"SCRUM-92", "SCRUM-100"})
    void theLateFineStopsGrowingAtTheCap() {
        assertThat(policy.capLateFine(4_999)).isEqualTo(4_999);
        assertThat(policy.capLateFine(5_000)).isEqualTo(5_000);
        assertThat(policy.capLateFine(14_400)).isEqualTo(5_000);
        assertThat(policy.capLateFine(0)).isZero();
    }

    @Test
    @Requirement("SCRUM-100")
    void aScooterIsDeclaredLostFrom48HoursLate() {
        assertThat(policy.mayDeclareLost(Duration.ofHours(48).minusSeconds(1))).isFalse();
        assertThat(policy.mayDeclareLost(Duration.ofHours(48))).isTrue();
    }

    @Test
    @Requirement("SCRUM-100")
    void theLossFineIsWaivedUpTo14DaysAfterTheLoss() {
        assertThat(policy.mayWaiveLossFine(DECLARED, DECLARED.plus(Duration.ofDays(14)))).isTrue();
        assertThat(policy.mayWaiveLossFine(DECLARED, DECLARED.plus(Duration.ofDays(14)).plusSeconds(1)))
                .isFalse();
    }

    @Test
    @Requirement("SCRUM-100")
    void amountsAndTimesMustMakeSense() {
        assertThatThrownBy(() -> new LateReturnPolicy(-1, Duration.ofHours(48), 30_000, Duration.ofDays(14)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LateReturnPolicy(5_000, Duration.ZERO, 30_000, Duration.ofDays(14)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LateReturnPolicy(5_000, Duration.ofHours(48), -1, Duration.ofDays(14)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LateReturnPolicy(5_000, Duration.ofHours(48), 30_000, Duration.ofDays(-1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
