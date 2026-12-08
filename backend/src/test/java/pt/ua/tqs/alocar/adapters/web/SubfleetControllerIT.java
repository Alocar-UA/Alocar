package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pt.ua.tqs.alocar.TestTokens;
import pt.ua.tqs.alocar.TestcontainersConfiguration;
import pt.ua.tqs.alocar.application.SubfleetService;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/**
 * US10 through HTTP, service, JPA and Flyway on a real PostgreSQL, using the seeded franchise. BR12:
 * requests are made by the franchisee of the franchise (the demonstration one for «Vale da Ria»).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestTokens.class})
class SubfleetControllerIT {

    /** Names of the subfleets these tests create, so they can be removed afterwards. */
    private static final String TEST_NAME = "Residência de teste US10";

    private static final String OTHER_CITY = "Porto Sereno (teste US10)";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SubfleetService subfleetService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private FranchiseRepository franchiseRepository;

    @Autowired
    private SubfleetRepository subfleetRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TestTokens tokens;

    private long valeDaRia;

    @BeforeEach
    void setUp() {
        valeDaRia = jdbc.queryForObject("SELECT id FROM franchises WHERE city = 'Vale da Ria'", Long.class);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM accounts WHERE email LIKE '%@us10.teste.exemplo.pt'");
        jdbc.update("DELETE FROM residents WHERE email LIKE '%@us10.teste.exemplo.pt'");
        jdbc.update("DELETE FROM subfleets WHERE name LIKE ?", TEST_NAME + "%");
        jdbc.update("DELETE FROM franchises WHERE city = ?", OTHER_CITY);
    }

    @Test
    @Requirement("SCRUM-98")
    void createdSubfleetBelongsToTheFranchiseAndHasAnActiveJoinLink() {
        MvcTestResult result = create(valeDaRia, TEST_NAME);

        assertThat(result).hasStatus(201);
        long id = this.<Number>json(result, "$.id").longValue();
        assertThat(result).headers().hasValue("Location", "/api/v1/subfleets/" + id);
        assertThat(result).bodyJson().extractingPath("$.name").isEqualTo(TEST_NAME);
        assertThat(result).bodyJson().extractingPath("$.franchiseId").asNumber().isEqualTo((int) valeDaRia);
        assertThat(result).bodyJson().extractingPath("$.joinLinkActive").isEqualTo(true);
        assertThat(this.<String>json(result, "$.joinToken")).isNotBlank();
        assertThat(asFranchisee(mvc.get().uri("/api/v1/subfleets/{id}", id))).hasStatus(200);
    }

    @Test
    @Requirement("SCRUM-98")
    void franchiseListsItsSubfleetsByName() {
        create(valeDaRia, TEST_NAME + " B");
        create(valeDaRia, TEST_NAME + " A");

        MvcTestResult result = asFranchisee(mvc.get().uri("/api/v1/franchises/{id}/subfleets", valeDaRia));

        assertThat(result).hasStatus(200);
        assertThat(result)
                .bodyJson()
                .extractingPath("$[*].name")
                .asArray()
                .containsSubsequence(TEST_NAME + " A", TEST_NAME + " B")
                .contains("Residencial Quinta das Acácias");
    }

    /**
     * The token is only returned to whoever creates the subfleet or replaces its link, and to who
     * shares it (the subfleet's manager and franchisee, US08). Lists never show it, and the
     * franchisor, who only reads (BR12), does not get it either.
     */
    @Test
    @Requirement("SCRUM-98")
    void readingSubfleetsDoesNotShowTheJoinToken() {
        long id = this.<Number>json(create(valeDaRia, TEST_NAME), "$.id").longValue();

        MvcTestResult one = mvc.get()
                .uri("/api/v1/subfleets/{id}", id)
                .header(HttpHeaders.AUTHORIZATION, tokens.franchisor())
                .exchange();
        MvcTestResult all = mvc.get()
                .uri("/api/v1/franchises/{id}/subfleets", valeDaRia)
                .header(HttpHeaders.AUTHORIZATION, tokens.franchisor())
                .exchange();

        assertThat(one).hasStatus(200);
        Map<String, Object> subfleet = json(one, "$");
        assertThat(subfleet).doesNotContainKey("joinToken").containsEntry("joinLinkActive", true);
        assertThat(all).hasStatus(200);
        List<Map<String, Object>> subfleets = json(all, "$");
        assertThat(subfleets).isNotEmpty().allSatisfy(s -> assertThat(s).doesNotContainKey("joinToken"));
    }

    @Test
    @Requirement("SCRUM-98")
    void unknownFranchiseIsNotFound() {
        assertThat(create(999_999L, TEST_NAME)).hasStatus(404);
        assertThat(asFranchisee(mvc.get().uri("/api/v1/franchises/999999/subfleets"))).hasStatus(404);
    }

    @Test
    @Requirement("SCRUM-98")
    void missingNameIsABadRequest() {
        assertThat(create(valeDaRia, " ")).hasStatus(400);
    }

    /** The name holds up to 100 characters (the column size); 101 is refused before reaching it. */
    @Test
    @Requirement("SCRUM-98")
    void nameHoldsUpTo100Characters() {
        String name100 = TEST_NAME + " " + "x".repeat(100 - TEST_NAME.length() - 1);
        assertThat(name100).hasSize(100);

        assertThat(create(valeDaRia, name100 + "y")).hasStatus(400);
        MvcTestResult accepted = create(valeDaRia, name100);
        assertThat(accepted).hasStatus(201);
        assertThat(accepted).bodyJson().extractingPath("$.name").isEqualTo(name100);
    }

    @Test
    @Requirement("SCRUM-98")
    void nameAlreadyUsedInTheFranchiseIsRefused() {
        assertThat(create(valeDaRia, TEST_NAME)).hasStatus(201);

        MvcTestResult result = create(valeDaRia, " " + TEST_NAME + " ");

        assertThat(result).hasStatus(409);
        assertThat(result).bodyJson().extractingPath("$.rule").isEqualTo("SUBFLEET_NAME_TAKEN");
    }

    /**
     * When two requests pass the name check together, the database refuses the second insert. The
     * service only reports SUBFLEET_NAME_TAKEN for this constraint, so its name must match.
     */
    @Test
    @Requirement("SCRUM-98")
    void databaseRefusesADuplicateNameWithTheNameConstraint() {
        Franchise franchise = franchiseRepository.findById(valeDaRia).orElseThrow();
        subfleetRepository.saveAndFlush(new Subfleet(franchise, TEST_NAME));

        Throwable refused = catchThrowable(() -> subfleetRepository.saveAndFlush(new Subfleet(franchise, TEST_NAME)));

        assertThat(refused).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(Stream.iterate(refused, Objects::nonNull, Throwable::getCause))
                .filteredOn(ConstraintViolationException.class::isInstance)
                .map(cause -> ((ConstraintViolationException) cause).getConstraintName())
                .containsExactly("subfleets_franchise_name_key");
    }

    @Test
    @Requirement("SCRUM-98")
    void anotherFranchiseCanUseTheSameName() {
        long portoSereno =
                jdbc.queryForObject("INSERT INTO franchises (city) VALUES (?) RETURNING id", Long.class, OTHER_CITY);
        Account portoSerenoFranchisee = accountRepository.save(
                Account.invitedFranchisee(portoSereno, "franqueado." + UUID.randomUUID() + "@us10.teste.exemplo.pt", Instant.now()));
        assertThat(create(valeDaRia, TEST_NAME)).hasStatus(201);

        assertThat(create(portoSereno, TEST_NAME, tokens.forAccount(portoSerenoFranchisee))).hasStatus(201);
    }

    @Test
    @Requirement("SCRUM-98")
    void newJoinLinkReplacesThePreviousOne() {
        MvcTestResult created = create(valeDaRia, TEST_NAME);
        long id = this.<Number>json(created, "$.id").longValue();
        String previous = json(created, "$.joinToken");

        MvcTestResult result = asFranchisee(mvc.post().uri("/api/v1/subfleets/{id}/join-link", id));

        assertThat(result).hasStatus(200);
        assertThat(result).headers().doesNotContainHeader("Location");
        assertThat(result).bodyJson().extractingPath("$.subfleetId").asNumber().isEqualTo((int) id);
        assertThat(result).bodyJson().extractingPath("$.active").isEqualTo(true);
        String token = json(result, "$.token");
        assertThat(token).isNotBlank().isNotEqualTo(previous);
        assertThat(signUp(previous, "antigo")).hasStatus(404);
        assertThat(signUp(token, "novo")).hasStatus(201);
    }

    @Test
    @Requirement("SCRUM-98")
    void disabledJoinLinkRefusesNewAccountsButKeepsExistingResidents() {
        MvcTestResult created = create(valeDaRia, TEST_NAME);
        long id = this.<Number>json(created, "$.id").longValue();
        String token = json(created, "$.joinToken");
        assertThat(signUp(token, "antes")).hasStatus(201);

        assertThat(asFranchisee(mvc.delete().uri("/api/v1/subfleets/{id}/join-link", id))).hasStatus(204);

        assertThat(signUp(token, "depois")).hasStatus(410);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM residents WHERE subfleet_id = ?", Integer.class, id))
                .isEqualTo(1);
        assertThat(asFranchisee(mvc.get().uri("/api/v1/subfleets/{id}", id)))
                .bodyJson()
                .extractingPath("$.joinLinkActive")
                .isEqualTo(false);
    }

    /** Disabling is idempotent: a link that is already disabled stays disabled. */
    @Test
    @Requirement("SCRUM-98")
    void disablingTwiceIsAccepted() {
        long id = this.<Number>json(create(valeDaRia, TEST_NAME), "$.id").longValue();

        assertThat(asFranchisee(mvc.delete().uri("/api/v1/subfleets/{id}/join-link", id))).hasStatus(204);
        assertThat(asFranchisee(mvc.delete().uri("/api/v1/subfleets/{id}/join-link", id))).hasStatus(204);
    }

    /**
     * A link is replaced while a disable of the same subfleet is running. The disable must wait for
     * the replacement instead of writing back the token it read before, which would leave the
     * franchisee with a token that does not work.
     */
    @Test
    @Requirement("SCRUM-98")
    void disablingWaitsForALinkBeingReplacedAndKeepsTheNewToken() throws Exception {
        long id = this.<Number>json(create(valeDaRia, TEST_NAME), "$.id").longValue();
        String newToken = "token-us10-" + UUID.randomUUID();
        AtomicReference<CompletableFuture<Void>> disabling = new AtomicReference<>();

        new TransactionTemplate(transactionManager).executeWithoutResult(replacing -> {
            jdbc.queryForObject("SELECT id FROM subfleets WHERE id = ? FOR UPDATE", Long.class, id);
            disabling.set(CompletableFuture.runAsync(() -> subfleetService.disableJoinLink(id)));
            awaitATransactionWaitingForALock();
            jdbc.update("UPDATE subfleets SET join_token = ? WHERE id = ?", newToken, id);
        });
        disabling.get().get(10, TimeUnit.SECONDS);

        assertThat(jdbc.queryForMap("SELECT join_token, join_link_active FROM subfleets WHERE id = ?", id))
                .containsEntry("join_token", newToken)
                .containsEntry("join_link_active", false);
    }

    @Test
    @Requirement("SCRUM-98")
    void joinLinkOfAnUnknownSubfleetIsNotFound() {
        assertThat(asFranchisee(mvc.post().uri("/api/v1/subfleets/999999/join-link"))).hasStatus(404);
        assertThat(asFranchisee(mvc.delete().uri("/api/v1/subfleets/999999/join-link"))).hasStatus(404);
        assertThat(asFranchisee(mvc.get().uri("/api/v1/subfleets/999999"))).hasStatus(404);
    }

    /** Waits until another transaction is blocked by a row this test holds (pg_locks is read live). */
    private void awaitATransactionWaitingForALock() {
        Instant deadline = Instant.now().plusSeconds(10);
        while (jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class) == 0) {
            assertThat(Instant.now()).as("another transaction waits for the lock").isBefore(deadline);
            Thread.onSpinWait();
        }
    }

    private MvcTestResult create(long franchiseId, String name) {
        return create(franchiseId, name, tokens.franchisee());
    }

    private MvcTestResult create(long franchiseId, String name, String authorization) {
        return mvc.post()
                .uri("/api/v1/franchises/{id}/subfleets", franchiseId)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"%s\"}".formatted(name))
                .exchange();
    }

    /** BR12: the request as the franchisee of «Vale da Ria». */
    private MvcTestResult asFranchisee(MockMvcTester.MockMvcRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, tokens.franchisee()).exchange();
    }

    private MvcTestResult signUp(String joinToken, String who) {
        return mvc.post()
                .uri("/api/v1/residents")
                .contentType(MediaType.APPLICATION_JSON)
                .content(("{\"joinToken\": \"%s\", \"name\": \"Marta Lopes\", \"email\": \"%s@us10.teste.exemplo.pt\","
                                + " \"password\": \"uma frase longa e secreta para o teste\"}")
                        .formatted(joinToken, who))
                .exchange();
    }

    private <T> T json(MvcTestResult result, String path) {
        try {
            return JsonPath.read(result.getResponse().getContentAsString(), path);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
