package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.TestcontainersConfiguration;
import pt.ua.tqs.alocar.application.DemoAccountsInitializer;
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

    @Autowired
    private DemoAccountsInitializer demoAccountsInitializer;

    private Long newSubfleet(String name) {
        return jdbc.queryForObject(
                "INSERT INTO subfleets (name, join_token, franchise_id) VALUES (?, gen_random_uuid()::text,"
                        + " (SELECT id FROM franchises WHERE city = 'Vale da Ria')) RETURNING id",
                Long.class,
                name);
    }

    @Test
    void anInvitedAccountInTheDemoDomainNeverGetsTheDemoPassword() {
        // The test context sets alocar.demo.password; running the initializer again must not touch it.
        Long subfleetId = newSubfleet("Residência Domínio Demo");
        Account invited = accounts.saveAndFlush(Account.invitedManager(subfleetId, "x@alocar.demo", Instant.now()));

        demoAccountsInitializer.run(null);

        Account reloaded = accounts.findById(invited.getId()).orElseThrow();
        assertThat(reloaded.isDemo()).isFalse();
        assertThat(reloaded.getPasswordHash()).isNull();
    }

    /** Rolled back: the seeded demo manager is changed only inside this test's transaction. */
    @Test
    @Transactional
    @Requirement("SCRUM-361")
    void theDemoPasswordSkipsADemoAccountWithAPendingActivation() {
        jdbc.update("UPDATE accounts SET password_hash = NULL, activation_token_hash = ?, activation_expires_at = ?"
                        + " WHERE email = 'gestor.acacias@alocar.demo'",
                "c".repeat(64),
                Timestamp.from(Instant.now().plusSeconds(3600)));

        demoAccountsInitializer.run(null);

        Account manager = accounts.findByEmail("gestor.acacias@alocar.demo").orElseThrow();
        assertThat(manager.getPasswordHash()).isNull();
        assertThat(manager.getActivationTokenHash()).isEqualTo("c".repeat(64));
    }

    @Test
    void aStaleCopyOfAnAccountIsNotSavedOverANewerOne() {
        Long subfleetId = newSubfleet("Residência Versão");
        Long id = accounts.saveAndFlush(Account.invitedManager(subfleetId, "versao@exemplo.pt", Instant.now()))
                .getId();
        Account first = accounts.findById(id).orElseThrow();
        Account stale = accounts.findById(id).orElseThrow();

        first.startActivation("a".repeat(64), Instant.now().plusSeconds(3600));
        accounts.saveAndFlush(first);
        stale.startActivation("b".repeat(64), Instant.now().plusSeconds(3600));

        assertThatThrownBy(() -> accounts.saveAndFlush(stale))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        assertThat(accounts.findById(id).orElseThrow().getActivationTokenHash()).isEqualTo("a".repeat(64));
    }

    @Test
    void demoAccountsExistWithTheirRoleAndScope() {
        // Other ITs add accounts and the test context sets the demo password at startup, so this checks
        // the six seeded accounts by email; DemoAccountsInitializerIT checks they are seeded without password.
        Long valeDaRia = jdbc.queryForObject("SELECT id FROM franchises WHERE city = 'Vale da Ria'", Long.class);
        Long acacias = jdbc.queryForObject(
                "SELECT id FROM subfleets WHERE name = 'Residencial Quinta das Acácias'", Long.class);

        Account franchisor = accounts.findByEmail("franqueador@alocar.demo").orElseThrow();
        assertThat(franchisor.getRole()).isEqualTo(Role.FRANCHISOR);
        assertThat(franchisor.getResidentId()).isNull();
        assertThat(franchisor.getSubfleetId()).isNull();
        assertThat(franchisor.getFranchiseId()).isNull();

        Account franchisee = accounts.findByEmail("franqueado.valedaria@alocar.demo").orElseThrow();
        assertThat(franchisee.getRole()).isEqualTo(Role.FRANCHISEE);
        assertThat(franchisee.getFranchiseId()).isEqualTo(valeDaRia);

        Account manager = accounts.findByEmail("gestor.acacias@alocar.demo").orElseThrow();
        assertThat(manager.getRole()).isEqualTo(Role.MANAGER);
        assertThat(manager.getSubfleetId()).isEqualTo(acacias);

        List<Long> seededResidents = jdbc.queryForList(
                "SELECT id FROM residents WHERE name IN ('Tiago Mendes', 'Rita Faria', 'Hugo Pires')", Long.class);
        assertThat(seededResidents).hasSize(3);
        for (Long residentId : seededResidents) {
            String email = jdbc.queryForObject("SELECT email FROM residents WHERE id = ?", String.class, residentId);
            Account resident = accounts.findByEmail(email).orElseThrow();
            assertThat(resident.getRole()).isEqualTo(Role.RESIDENT);
            assertThat(resident.getResidentId()).isEqualTo(residentId);
        }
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
