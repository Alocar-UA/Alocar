package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.TestcontainersConfiguration;

/**
 * US12 on a real PostgreSQL (V18): a use whose scooter was declared lost keeps when it happened, and its
 * loss fine is kept as a payment of its own that can be refunded.
 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class})
class LostUsePersistenceIT {

    private static final Instant STARTED = Instant.parse("2026-11-23T08:35:00Z");
    private static final Instant LOST = Instant.parse("2026-11-25T12:35:00Z");

    @Autowired
    private UseRepository uses;

    @Autowired
    private PaymentRepository payments;

    @Autowired
    private ScooterRepository scooters;

    @Autowired
    private ResidentRepository residents;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcTemplate jdbc;

    private Long scooterId;

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM payments WHERE use_id IN (SELECT id FROM uses WHERE scooter_id = ?)", scooterId);
        jdbc.update("DELETE FROM uses WHERE scooter_id = ?", scooterId);
        jdbc.update("UPDATE scooters SET status = 'AVAILABLE' WHERE id = ?", scooterId);
    }

    @Test
    @Requirement("SCRUM-100")
    void aLostUseAndItsLossFineAreKeptAndTheFineIsRefunded() {
        Long useId = transaction.execute(status -> {
            Scooter scooter = scooters.findByCode("TR-002").orElseThrow();
            scooterId = scooter.getId();
            scooter.pickUp();
            Use use = uses.save(new Use(tiago(), scooter, STARTED, 240, 1_200));
            scooter.declareLost();
            use.declareLost(LOST, 5_000);
            payments.save(new Payment(use, PaymentKind.FINE, 5_000, PaymentStatus.PAID, LOST));
            payments.save(new Payment(use, PaymentKind.LOSS, 30_000, PaymentStatus.PAID, LOST));
            return use.getId();
        });

        transaction.executeWithoutResult(status -> {
            Use read = uses.findById(useId).orElseThrow();
            assertThat(read.isLost()).isTrue();
            assertThat(read.getLostAt()).isEqualTo(LOST);
            assertThat(read.getEndedAt()).isEqualTo(LOST);
            assertThat(read.getScooter().getStatus()).isEqualTo(ScooterStatus.RETIRED);
            payments.findByUseIdAndKind(useId, PaymentKind.LOSS).orElseThrow().refund();
        });

        Payment loss = payments.findByUseIdAndKind(useId, PaymentKind.LOSS).orElseThrow();
        assertThat(loss.getAmountCents()).isEqualTo(30_000);
        assertThat(loss.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(payments.findByUseIdAndKind(useId, PaymentKind.FINE).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.PAID);
    }

    @Test
    @Requirement("SCRUM-100")
    void aUseIsLostOnlyWhenItEnds() {
        Long useId = transaction.execute(status -> {
            Scooter scooter = scooters.findByCode("TR-002").orElseThrow();
            scooterId = scooter.getId();
            scooter.pickUp();
            return uses.save(new Use(tiago(), scooter, STARTED, 240, 1_200)).getId();
        });

        assertThatThrownBy(() -> jdbc.update("UPDATE uses SET lost_at = ? WHERE id = ?", java.sql.Timestamp.from(LOST), useId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Resident tiago() {
        return residents.findAll().stream()
                .filter(r -> r.getName().equals("Tiago Mendes"))
                .findFirst()
                .orElseThrow();
    }
}
