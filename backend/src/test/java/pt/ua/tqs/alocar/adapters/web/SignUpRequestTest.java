package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.Test;

class SignUpRequestTest {

    @Test
    @Requirement("SCRUM-361")
    void toStringKeepsTheJoinTokenAndThePasswordOutOfLogs() {
        SignUpRequest request =
                new SignUpRequest("segredo-do-link", "Marta Lopes", "marta@exemplo.pt", "uma frase longa e secreta");

        assertThat(request.toString())
                .contains("joinToken=***", "password=***", "name=Marta Lopes", "email=marta@exemplo.pt")
                .doesNotContain("segredo-do-link", "uma frase longa e secreta");
    }
}
