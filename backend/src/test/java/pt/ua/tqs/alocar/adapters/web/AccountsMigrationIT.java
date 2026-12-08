package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * BR12 / US16: what V13 and V14 do to data that existed before them, on a database migrated in two
 * steps (up to V11, some data, then the rest).
 */
class AccountsMigrationIT {

    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"));

    private static JdbcTemplate jdbc;

    @BeforeAll
    static void migrateWithANamesakeOfADemoResident() {
        POSTGRES.start();
        DriverManagerDataSource dataSource =
                new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        flyway(dataSource).target("11").load().migrate();
        // A resident who joined before V13 and happens to share a demo resident's name.
        jdbc.update("INSERT INTO residents (name, subfleet_id, email) SELECT 'Tiago Mendes', id,"
                + " 'tiago.mendes@outro.exemplo' FROM subfleets WHERE name = 'Residencial Quinta das Acácias'");
        flyway(dataSource).load().migrate();
    }

    @AfterAll
    static void stop() {
        POSTGRES.stop();
    }

    private static FluentConfiguration flyway(DriverManagerDataSource ds) {
        return Flyway.configure().dataSource(ds).locations("classpath:db/migration");
    }

    @Test
    @Requirement("SCRUM-361")
    void residentDemoAccountsAreTheSeededEmailsNotTheirNames() {
        assertThat(jdbc.queryForList("SELECT email FROM accounts WHERE demo AND role = 'RESIDENT'", String.class))
                .containsExactlyInAnyOrder(
                        "tiago.mendes.1@exemplo.pt", "rita.faria.2@exemplo.pt", "hugo.pires.3@exemplo.pt");
        assertThat(jdbc.queryForObject(
                        "SELECT demo FROM accounts WHERE email = 'tiago.mendes@outro.exemplo'", Boolean.class))
                .isFalse();
    }

    @Test
    @Requirement("SCRUM-361")
    void franchiseCityIsUniqueIgnoringCase() {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO franchises (city) VALUES ('VALE DA RIA')"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
