package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import org.junit.jupiter.api.Test;

class PasswordPolicyTest {

    private final PasswordPolicy policy = new PasswordPolicy(Set.of("correcthorsebatterystaple"));

    @Test
    void rejectsFourteenCodePoints() {
        assertThatThrownBy(() -> policy.check("a".repeat(14)))
                .isInstanceOf(InvalidPasswordException.class)
                .hasMessage("A password tem de ter pelo menos 15 caracteres");
    }

    @Test
    void acceptsFifteen() {
        assertThatCode(() -> policy.check("a".repeat(15))).doesNotThrowAnyException();
    }

    @Test
    void acceptsSixtyFour() {
        assertThatCode(() -> policy.check("a".repeat(64))).doesNotThrowAnyException();
    }

    @Test
    void rejectsSixtyFive() {
        assertThatThrownBy(() -> policy.check("a".repeat(65)))
                .isInstanceOf(InvalidPasswordException.class)
                .hasMessage("A password não pode ter mais de 64 caracteres");
    }

    @Test
    void countsCodePointsNotChars() {
        assertThatCode(() -> policy.check("😀".repeat(15))).doesNotThrowAnyException();
    }

    @Test
    void rejectsOverSeventyTwoBytes() {
        assertThatThrownBy(() -> policy.check("ã".repeat(40)))
                .isInstanceOf(InvalidPasswordException.class)
                .hasMessageContaining("72 bytes");
    }

    @Test
    void acceptsSeventyTwoBytes() {
        assertThatCode(() -> policy.check("ã".repeat(36))).doesNotThrowAnyException();
    }

    @Test
    void rejectsBlocklistedIgnoringCase() {
        assertThatThrownBy(() -> policy.check("CorrectHorseBatteryStaple"))
                .isInstanceOf(InvalidPasswordException.class)
                .hasMessage("Esta password é demasiado comum; escolha outra");
    }

    @Test
    void doesNotRequireCompositionRules() {
        assertThatCode(() -> policy.check("aaaaaaaaaaaaaaa")).doesNotThrowAnyException();
    }

    @Test
    void rejectsNull() {
        assertThatThrownBy(() -> policy.check(null)).isInstanceOf(InvalidPasswordException.class);
    }

    @Test
    void loadsBundledList() {
        PasswordPolicy bundled = new PasswordPolicy();
        assertThat(bundled.blocklist()).isNotEmpty();
        assertThat(bundled.blocklist()).allSatisfy(entry -> assertThat(entry.codePointCount(0, entry.length()))
                .isGreaterThanOrEqualTo(PasswordPolicy.MIN_LENGTH));
    }
}
