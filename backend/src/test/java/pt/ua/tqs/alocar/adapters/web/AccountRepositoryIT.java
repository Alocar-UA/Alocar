package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.TestcontainersConfiguration;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;
import pt.ua.tqs.alocar.domain.Role;

/** The accounts table, its scope constraints and the seeded demonstration accounts. */
@SpringBootTest
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class})
class AccountRepositoryIT {

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void demoAccountsExistWithoutPassword() {
        List<String> emails = jdbc.queryForList(
                "SELECT email FROM accounts WHERE password_hash IS NULL", String.class);
        assertThat(emails)
                .contains("franqueador@alocar.demo", "franqueado.valedaria@alocar.demo", "gestor.acacias@alocar.demo");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM accounts", Integer.class)).isEqualTo(6);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM accounts a JOIN residents r ON r.id = a.resident_id"
                                + " WHERE a.email = r.email AND a.role = 'RESIDENT'",
                        Integer.class))
                .isEqualTo(3);
        assertThat(accounts.findByEmail("franqueador@alocar.demo").orElseThrow().getRole())
                .isEqualTo(Role.FRANCHISOR);
    }

    @Test
    void scopeCheckRefusesManagerWithoutSubfleet() {
        assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO accounts (email, role) VALUES ('sem.ambito@alocar.demo', 'MANAGER')"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void onlyOneManagerPerSubfleetAndOneFranchiseePerFranchise() {
        Long subfleetId = jdbc.queryForObject(
                "SELECT subfleet_id FROM accounts WHERE email = 'gestor.acacias@alocar.demo'", Long.class);
        Long franchiseId = jdbc.queryForObject(
                "SELECT franchise_id FROM accounts WHERE email = 'franqueado.valedaria@alocar.demo'", Long.class);
        assertThatThrownBy(() -> accounts.saveAndFlush(
                        Account.invitedManager(subfleetId, "outro.gestor@alocar.demo", Instant.now())))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> accounts.saveAndFlush(
                        Account.invitedFranchisee(franchiseId, "outro.franqueado@alocar.demo", Instant.now())))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(accounts.findBySubfleetIdAndRole(subfleetId, Role.MANAGER)).isPresent();
        assertThat(accounts.findByFranchiseIdAndRole(franchiseId, Role.FRANCHISEE)).isPresent();
        assertThat(accounts.existsByEmail("gestor.acacias@alocar.demo")).isTrue();
    }
}
