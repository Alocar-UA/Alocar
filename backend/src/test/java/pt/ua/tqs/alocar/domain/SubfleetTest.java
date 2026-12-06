package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.Test;

/**
 * US01 and US10: each subfleet (residence) belongs to a franchise and has its own join link, which
 * the franchisee can replace or disable.
 */
class SubfleetTest {

    private final Franchise valeDaRia = new Franchise("Vale da Ria");

    @Test
    @Requirement("SCRUM-89")
    void newSubfleetHasAnActiveJoinLink() {
        Subfleet subfleet = new Subfleet(valeDaRia, "Residência Ria Nova");

        assertThat(subfleet.getJoinToken()).isNotBlank();
        assertThat(subfleet.isJoinLinkActive()).isTrue();
    }

    @Test
    @Requirement("SCRUM-89")
    void eachSubfleetHasItsOwnJoinToken() {
        assertThat(new Subfleet(valeDaRia, "Residência Ria Nova").getJoinToken())
                .isNotEqualTo(new Subfleet(valeDaRia, "Residência Salinas").getJoinToken());
    }

    @Test
    @Requirement("SCRUM-89")
    void disabledJoinLinkIsNoLongerActive() {
        Subfleet subfleet = new Subfleet(valeDaRia, "Residência Ria Nova");

        subfleet.disableJoinLink();

        assertThat(subfleet.isJoinLinkActive()).isFalse();
    }

    @Test
    @Requirement("SCRUM-98")
    void subfleetBelongsToTheFranchiseThatCreatedIt() {
        Subfleet subfleet = new Subfleet(valeDaRia, "Residência Ria Nova");

        assertThat(subfleet.getFranchise()).isSameAs(valeDaRia);
        assertThat(subfleet.getName()).isEqualTo("Residência Ria Nova");
    }

    @Test
    @Requirement("SCRUM-98")
    void subfleetNeedsAFranchiseAndAName() {
        assertThatThrownBy(() -> new Subfleet(null, "Residência Ria Nova"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Subfleet(valeDaRia, " ")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @Requirement("SCRUM-98")
    void newJoinLinkReplacesThePreviousToken() {
        Subfleet subfleet = new Subfleet(valeDaRia, "Residência Ria Nova");
        String previous = subfleet.getJoinToken();

        subfleet.generateJoinLink();

        assertThat(subfleet.getJoinToken()).isNotBlank().isNotEqualTo(previous);
        assertThat(subfleet.isJoinLinkActive()).isTrue();
    }

    @Test
    @Requirement("SCRUM-98")
    void newJoinLinkReopensSignUpAfterTheLinkWasDisabled() {
        Subfleet subfleet = new Subfleet(valeDaRia, "Residência Ria Nova");
        subfleet.disableJoinLink();

        subfleet.generateJoinLink();

        assertThat(subfleet.isJoinLinkActive()).isTrue();
    }
}
