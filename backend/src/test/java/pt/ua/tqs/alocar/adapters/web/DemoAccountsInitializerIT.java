package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.tqs.alocar.TestcontainersConfiguration;

/**
 * BR12: V13 seeds the demonstration accounts without a password (the repository is public), and
 * without alocar.demo.password nothing gives them one.
 */
@SpringBootTest(properties = "alocar.demo.password=")
@Import(TestcontainersConfiguration.class)
class DemoAccountsInitializerIT {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void withoutTheDemoPasswordTheSeededAccountsHaveNone() {
        List<String> withoutPassword =
                jdbc.queryForList("SELECT email FROM accounts WHERE password_hash IS NULL", String.class);

        assertThat(withoutPassword)
                .containsExactlyInAnyOrder(
                        "franqueador@alocar.demo",
                        "franqueado.valedaria@alocar.demo",
                        "gestor.acacias@alocar.demo",
                        "tiago.mendes.1@exemplo.pt",
                        "rita.faria.2@exemplo.pt",
                        "hugo.pires.3@exemplo.pt");
    }

    @Test
    void onlyTheSixDocumentedAccountsAreMarkedAsDemo() {
        List<String> demo = jdbc.queryForList("SELECT email FROM accounts WHERE demo", String.class);

        assertThat(demo)
                .containsExactlyInAnyOrder(
                        "franqueador@alocar.demo",
                        "franqueado.valedaria@alocar.demo",
                        "gestor.acacias@alocar.demo",
                        "tiago.mendes.1@exemplo.pt",
                        "rita.faria.2@exemplo.pt",
                        "hugo.pires.3@exemplo.pt");
    }
}
