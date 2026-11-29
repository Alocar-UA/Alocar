package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.Test;

/** US01: each subfleet (residence) has its own join link, which the franchisee can disable. */
class SubfleetTest {

    @Test
    @Requirement("SCRUM-89")
    void newSubfleetHasAnActiveJoinLink() {
        Subfleet subfleet = new Subfleet("Residência Ria Nova");

        assertThat(subfleet.getJoinToken()).isNotBlank();
        assertThat(subfleet.isJoinLinkActive()).isTrue();
    }

    @Test
    @Requirement("SCRUM-89")
    void eachSubfleetHasItsOwnJoinToken() {
        assertThat(new Subfleet("Residência Ria Nova").getJoinToken())
                .isNotEqualTo(new Subfleet("Residência Salinas").getJoinToken());
    }

    @Test
    @Requirement("SCRUM-89")
    void disabledJoinLinkIsNoLongerActive() {
        Subfleet subfleet = new Subfleet("Residência Ria Nova");

        subfleet.disableJoinLink();

        assertThat(subfleet.isJoinLinkActive()).isFalse();
    }
}
