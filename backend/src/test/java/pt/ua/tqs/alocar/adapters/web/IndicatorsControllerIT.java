package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pt.ua.tqs.alocar.MutableClock;
import pt.ua.tqs.alocar.TestClockConfiguration;
import pt.ua.tqs.alocar.TestTokens;
import pt.ua.tqs.alocar.TestcontainersConfiguration;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.Payment;
import pt.ua.tqs.alocar.domain.PaymentKind;
import pt.ua.tqs.alocar.domain.PaymentRepository;
import pt.ua.tqs.alocar.domain.PaymentStatus;
import pt.ua.tqs.alocar.domain.PickUpRefusal;
import pt.ua.tqs.alocar.domain.PickUpRefusalRepository;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

/**
 * US15 and US17 through HTTP, service and the native query on a real PostgreSQL. Each test saves its own cities
 * (ending in "(teste US15)") with subfleets, hubs, scooters, residents, uses, payments and refusals at
 * chosen Lisbon times, and removes them afterwards. Not transactional, like the other ITs. Each request
 * carries a token (BR12): the indicators are read by the franchisee of their city, the pick-ups are made
 * by the resident; their accounts are saved here too. Who else may read them is in {@link AccessControlIT}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class, TestTokens.class})
class IndicatorsControllerIT {

    private static final String TEST = " (teste US15)";
    private static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");
    private static final String ACCOUNTS = ".us15@exemplo.pt";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private FranchiseRepository franchises;

    @Autowired
    private SubfleetRepository subfleets;

    @Autowired
    private HubRepository hubs;

    @Autowired
    private ScooterRepository scooters;

    @Autowired
    private ResidentRepository residents;

    @Autowired
    private UseRepository uses;

    @Autowired
    private PaymentRepository payments;

    @Autowired
    private PickUpRefusalRepository refusals;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private TestTokens tokens;

    private Franchise valeDaRia;
    private Subfleet riaNova;
    private Subfleet salinas;
    private Hub hubRiaNova;
    private Hub hubSalinas;
    private int residentNumber;

    @BeforeEach
    void setUp() {
        clock.setLocal(2026, 11, 23, 10, 0);
        valeDaRia = franchises.save(new Franchise("Vale da Ria" + TEST));
        riaNova = subfleets.save(new Subfleet(valeDaRia, "Residência Ria Nova"));
        salinas = subfleets.save(new Subfleet(valeDaRia, "Residência Salinas"));
        subfleets.save(new Subfleet(valeDaRia, "Condomínio Jardim do Rio"));
        hubRiaNova = hubs.save(
                new Hub("Hub Ria Nova" + TEST, "A", 4, riaNova, LocalTime.of(7, 0), LocalTime.of(23, 0)));
        hubSalinas = hubs.save(new Hub("Hub Salinas" + TEST, "B", 4, salinas, null, null));
    }

    @AfterEach
    void cleanUp() {
        String franchiseIds = "SELECT id FROM franchises WHERE city LIKE '%" + TEST + "'";
        String subfleetIds = "SELECT id FROM subfleets WHERE franchise_id IN (" + franchiseIds + ")";
        String hubIds = "SELECT id FROM hubs WHERE subfleet_id IN (" + subfleetIds + ")";
        jdbc.update("DELETE FROM accounts WHERE email LIKE ?", "%" + ACCOUNTS);
        jdbc.update("DELETE FROM payments WHERE use_id IN (SELECT id FROM uses WHERE hub_id IN (" + hubIds + "))");
        jdbc.update("DELETE FROM uses WHERE hub_id IN (" + hubIds + ")");
        jdbc.update("DELETE FROM pick_up_refusals WHERE hub_id IN (" + hubIds + ")");
        jdbc.update("DELETE FROM scooters WHERE hub_id IN (" + hubIds + ")");
        jdbc.update("DELETE FROM residents WHERE subfleet_id IN (" + subfleetIds + ")");
        jdbc.update("DELETE FROM hubs WHERE subfleet_id IN (" + subfleetIds + ")");
        jdbc.update("DELETE FROM subfleets WHERE franchise_id IN (" + franchiseIds + ")");
        jdbc.update("DELETE FROM franchises WHERE city LIKE ?", "%" + TEST);
    }

    /**
     * Ria Nova: two returned uses (75 and 30 min), one late fine paid and one declined, two refusals.
     * Salinas: a use still going since 09:30 (30 min at 10:00). Jardim do Rio: nothing, still listed.
     */
    @Test
    @Requirement("SCRUM-103")
    void franchiseeSeesTheUseRevenueFinesAndRefusalsOfEachSubfleet() {
        Use first = returnedUse(scooter(hubRiaNova, "RN-1"), at(2026, 11, 10, 8, 0), 75, 300);
        payments.save(new Payment(first, PaymentKind.FINE, 300, PaymentStatus.PAID, first.getEndedAt()));
        Use second = returnedUse(scooter(hubRiaNova, "RN-2"), at(2026, 11, 12, 18, 0), 30, 150);
        payments.save(new Payment(second, PaymentKind.FINE, 200, PaymentStatus.DECLINED, second.getEndedAt()));
        refusals.save(new PickUpRefusal(hubRiaNova, at(2026, 11, 10, 8, 5)));
        refusals.save(new PickUpRefusal(hubRiaNova, at(2026, 11, 15, 12, 0)));
        Use going = uses.save(
                new Use(resident(salinas), scooter(hubSalinas, "SA-1"), at(2026, 11, 23, 9, 30), 60, 300, 20L));
        payments.save(new Payment(going, PaymentKind.USE, 300, PaymentStatus.PAID, going.getStartedAt()));

        MvcTestResult result = indicators(valeDaRia, "?from=2026-11-01&to=2026-11-30");

        assertThat(result)
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.franchiseId", v -> assertThat(v).asNumber().isEqualTo(valeDaRia.getId().intValue()))
                .hasPathSatisfying("$.from", v -> assertThat(v).asString().isEqualTo("2026-11-01"))
                .hasPathSatisfying("$.to", v -> assertThat(v).asString().isEqualTo("2026-11-30"));
        assertThat(rows(result))
                .containsExactly(
                        "Condomínio Jardim do Rio: 0 scooters, 0 uses, 0 min, 0 + 0 paid, 0 owed, 0 refused",
                        "Residência Ria Nova: 2 scooters, 2 uses, 105 min, 450 + 300 paid, 200 owed, 2 refused",
                        "Residência Salinas: 1 scooters, 1 uses, 30 min, 300 + 0 paid, 0 owed, 0 refused");
    }

    /** From the Lisbon midnight that starts the first day (included) to the one after the last day (excluded). */
    @Test
    @Requirement("SCRUM-103")
    void periodCoversWholeDaysInLisbonTime() {
        Scooter scooter = scooter(hubRiaNova, "RN-1");
        for (Instant instant : List.of(
                at(2026, 10, 31, 23, 59, 59),
                at(2026, 11, 1, 0, 0, 0),
                at(2026, 11, 30, 23, 59, 59),
                at(2026, 12, 1, 0, 0, 0))) {
            returnedUse(scooter, instant, 10, 50);
            refusals.save(new PickUpRefusal(hubRiaNova, instant));
        }

        assertThat(rows(indicators(valeDaRia, "?from=2026-11-01&to=2026-11-30")))
                .contains("Residência Ria Nova: 1 scooters, 2 uses, 20 min, 100 + 0 paid, 0 owed, 2 refused");
    }

    /** In summer time a Lisbon day starts at 23:00 UTC the day before. */
    @Test
    @Requirement("SCRUM-103")
    void inSummerTimeTheDayStartsAtLisbonMidnight() {
        Scooter scooter = scooter(hubRiaNova, "RN-1");
        returnedUse(scooter, Instant.parse("2026-09-30T22:59:59Z"), 10, 50);
        returnedUse(scooter, Instant.parse("2026-09-30T23:00:00Z"), 10, 50);

        assertThat(rows(indicators(valeDaRia, "?from=2026-10-01&to=2026-10-01")))
                .contains("Residência Ria Nova: 1 scooters, 1 uses, 10 min, 50 + 0 paid, 0 owed, 0 refused");
    }

    @Test
    @Requirement("SCRUM-103")
    void withoutDatesTheIndicatorsCoverTheMonthSoFar() {
        Scooter scooter = scooter(hubRiaNova, "RN-1");
        returnedUse(scooter, at(2026, 10, 31, 12, 0), 10, 50);
        returnedUse(scooter, at(2026, 11, 23, 8, 0), 10, 50);

        MvcTestResult result = indicators(valeDaRia, "");

        assertThat(result)
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.from", v -> assertThat(v).asString().isEqualTo("2026-11-01"))
                .hasPathSatisfying("$.to", v -> assertThat(v).asString().isEqualTo("2026-11-23"));
        assertThat(rows(result)).contains("Residência Ria Nova: 1 scooters, 1 uses, 10 min, 50 + 0 paid, 0 owed, 0 refused");
    }

    @Test
    @Requirement("SCRUM-103")
    void br12SubfleetsOfAnotherFranchiseAreNotShown() {
        Franchise portoSereno = franchises.save(new Franchise("Porto Sereno" + TEST));
        Subfleet farolAzul = subfleets.save(new Subfleet(portoSereno, "Residência Farol Azul"));
        Hub hubFarol = hubs.save(new Hub("Hub Farol Azul" + TEST, "F", 4, farolAzul, null, null));
        returnedUse(scooter(hubFarol, "FA-1"), at(2026, 11, 20, 9, 0), 10, 50);
        refusals.save(new PickUpRefusal(hubFarol, at(2026, 11, 20, 9, 5)));

        assertThat(rows(indicators(valeDaRia, "")))
                .containsExactly(
                        "Condomínio Jardim do Rio: 0 scooters, 0 uses, 0 min, 0 + 0 paid, 0 owed, 0 refused",
                        "Residência Ria Nova: 0 scooters, 0 uses, 0 min, 0 + 0 paid, 0 owed, 0 refused",
                        "Residência Salinas: 0 scooters, 0 uses, 0 min, 0 + 0 paid, 0 owed, 0 refused");
        assertThat(rows(indicators(portoSereno, "")))
                .containsExactly("Residência Farol Azul: 1 scooters, 1 uses, 10 min, 50 + 0 paid, 0 owed, 1 refused");
    }

    /**
     * The refusal is kept although the pick-up answers 409, and nothing else of the refused pick-up is:
     * no use, no payment, the scooters keep their state.
     */
    @Test
    @Requirement("SCRUM-103")
    void pickUpsRefusedBecauseTheScooterIsNotAvailableAreCountedForTheSubfleetOfItsHub() {
        Scooter free = scooter(hubRiaNova, "RN-1");
        Scooter inMaintenance =
                scooters.save(new Scooter("US15-RN-2", hubRiaNova, ScooterStatus.MAINTENANCE));
        Resident tiago = resident(riaNova);
        Resident rita = resident(riaNova);

        assertThat(pickUp(tiago, free, 60)).hasStatus(HttpStatus.CREATED);
        assertRefusedBy(pickUp(rita, free, 30), "BR3");
        assertRefusedBy(pickUp(rita, inMaintenance, 30), "BR3");

        assertThat(count("SELECT count(*) FROM uses WHERE resident_id = ?", rita.getId())).isZero();
        assertThat(count("SELECT count(*) FROM payments WHERE resident_id = ?", rita.getId())).isZero();
        assertThat(scooters.findById(free.getId()).orElseThrow().getStatus()).isEqualTo(ScooterStatus.IN_USE);
        assertThat(scooters.findById(inMaintenance.getId()).orElseThrow().getStatus())
                .isEqualTo(ScooterStatus.MAINTENANCE);
        assertThat(rows(indicators(valeDaRia, "")))
                .contains("Residência Ria Nova: 2 scooters, 1 uses, 0 min, 300 + 0 paid, 0 owed, 2 refused");
    }

    @Test
    @Requirement("SCRUM-103")
    void pickUpsRefusedByOtherRulesAreNotCounted() {
        Scooter scooter = scooter(hubRiaNova, "RN-1");
        Resident tiago = resident(riaNova);
        Resident hugo = resident(salinas);

        clock.setLocal(2026, 11, 23, 6, 59);
        assertRefusedBy(pickUp(tiago, scooter, 30), "BR3");
        clock.setLocal(2026, 11, 23, 10, 0);
        assertRefusedBy(pickUp(hugo, scooter, 30), "BR2");
        assertRefusedBy(pickUp(tiago, scooter, 9), "BR4");

        assertThat(rows(indicators(valeDaRia, "")))
                .contains("Residência Ria Nova: 1 scooters, 0 uses, 0 min, 0 + 0 paid, 0 owed, 0 refused");
    }

    @Test
    @Requirement("SCRUM-103")
    void unknownFranchiseIsNotFound() {
        assertThat(mvc.get()
                        .uri("/api/v1/franchises/{id}/indicators", 999_999)
                        .header(HttpHeaders.AUTHORIZATION, tokens.franchisor()))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    @Requirement("SCRUM-103")
    void periodEndingBeforeItStartsIsABadRequest() {
        assertThat(indicators(valeDaRia, "?from=2026-11-10&to=2026-11-09"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .hasPathSatisfying(
                        "$.detail",
                        v -> assertThat(v).asString().isEqualTo("A data de fim não pode ser anterior à data de início"));
    }

    @Test
    @Requirement("SCRUM-103")
    void malformedDateIsABadRequest() {
        assertThat(indicators(valeDaRia, "?from=2026-13-01")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    /**
     * US17: the franchisor sees one row per franchise, by city, adding up its subfleets for the period;
     * a franchise without subfleets has a row of zeros. Only this test's cities are checked: the network
     * also has the seed franchises and those of other tests.
     */
    @Test
    @Requirement("SCRUM-105")
    void franchisorComparesTheFranchisesSideBySide() {
        Use first = returnedUse(scooter(hubRiaNova, "RN-1"), at(2026, 11, 10, 8, 0), 75, 300);
        payments.save(new Payment(first, PaymentKind.FINE, 300, PaymentStatus.PAID, first.getEndedAt()));
        returnedUse(scooter(hubSalinas, "SA-1"), at(2026, 11, 12, 18, 0), 30, 150);
        refusals.save(new PickUpRefusal(hubRiaNova, at(2026, 11, 15, 12, 0)));
        Franchise ribeiraClara = franchises.save(new Franchise("Ribeira Clara" + TEST));
        Subfleet azinhaga = subfleets.save(new Subfleet(ribeiraClara, "Condomínio Azinhaga"));
        Hub hubAzinhaga = hubs.save(new Hub("Hub Azinhaga" + TEST, "C", 4, azinhaga, null, null));
        Use third = returnedUse(scooter(hubAzinhaga, "AZ-1"), at(2026, 11, 20, 9, 0), 40, 200);
        payments.save(new Payment(third, PaymentKind.FINE, 100, PaymentStatus.DECLINED, third.getEndedAt()));
        returnedUse(scooter(hubAzinhaga, "AZ-2"), at(2026, 10, 31, 9, 0), 60, 300);
        franchises.save(new Franchise("Vila Ventosa" + TEST));

        MvcTestResult result = network("?from=2026-11-01&to=2026-11-30");

        assertThat(result)
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.from", v -> assertThat(v).asString().isEqualTo("2026-11-01"))
                .hasPathSatisfying("$.to", v -> assertThat(v).asString().isEqualTo("2026-11-30"));
        assertThat(franchiseRows(result))
                .containsExactly(
                        "Ribeira Clara (teste US15): 1 subfleets, 2 scooters, 1 uses, 40 min, 200 + 0 paid, 100 owed, 0 refused",
                        "Vale da Ria (teste US15): 3 subfleets, 2 scooters, 2 uses, 105 min, 450 + 300 paid, 0 owed, 1 refused",
                        "Vila Ventosa (teste US15): 0 subfleets, 0 scooters, 0 uses, 0 min, 0 + 0 paid, 0 owed, 0 refused");
    }

    @Test
    @Requirement("SCRUM-105")
    void withoutDatesTheNetworkCoversTheMonthSoFar() {
        assertThat(network(""))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.from", v -> assertThat(v).asString().isEqualTo("2026-11-01"))
                .hasPathSatisfying("$.to", v -> assertThat(v).asString().isEqualTo("2026-11-23"));
    }

    @Test
    @Requirement("SCRUM-105")
    void networkPeriodEndingBeforeItStartsIsABadRequest() {
        assertThat(network("?from=2026-11-10&to=2026-11-09"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .hasPathSatisfying(
                        "$.detail",
                        v -> assertThat(v).asString().isEqualTo("A data de fim não pode ser anterior à data de início"));
    }

    /** US17: the network is read by the franchisor; who may not is in {@link AccessControlIT}. */
    private MvcTestResult network(String query) {
        return mvc.get()
                .uri("/api/v1/network/indicators" + query)
                .header(HttpHeaders.AUTHORIZATION, tokens.franchisor())
                .exchange();
    }

    /** Each franchise of this test in one line, so a failure shows the whole table. */
    private static List<String> franchiseRows(MvcTestResult result) {
        List<Map<String, Object>> franchises;
        try {
            franchises = JsonPath.read(result.getResponse().getContentAsString(), "$.franchises");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
        return franchises.stream()
                .filter(row -> ((String) row.get("city")).endsWith(TEST))
                .map(row -> "%s: %s subfleets, %s scooters, %s uses, %s min, %s + %s paid, %s owed, %s refused"
                        .formatted(
                                row.get("city"),
                                row.get("subfleets"),
                                row.get("scooters"),
                                row.get("uses"),
                                row.get("usedMinutes"),
                                row.get("revenueCents"),
                                row.get("finesPaidCents"),
                                row.get("finesOwedCents"),
                                row.get("refusedForLackOfScooters")))
                .toList();
    }

    private MvcTestResult indicators(Franchise franchise, String query) {
        return mvc.get()
                .uri("/api/v1/franchises/" + franchise.getId() + "/indicators" + query)
                .header(HttpHeaders.AUTHORIZATION, franchiseeAuthorization(franchise))
                .exchange();
    }

    /** BR12: the token of the franchisee of that city (account saved on first use, issued at the clock). */
    private String franchiseeAuthorization(Franchise franchise) {
        String email = "franqueado." + franchise.getId() + ACCOUNTS;
        Account franchisee = accounts.findByEmail(email)
                .orElseGet(() -> accounts.save(Account.invitedFranchisee(franchise.getId(), email, clock.instant())));
        return tokens.forAccount(franchisee);
    }

    /** Each subfleet in one line, so a failure shows the whole table. */
    private static List<String> rows(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.OK);
        List<Map<String, Object>> subfleets;
        try {
            subfleets = JsonPath.read(result.getResponse().getContentAsString(), "$.subfleets");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
        return subfleets.stream()
                .map(row -> "%s: %s scooters, %s uses, %s min, %s + %s paid, %s owed, %s refused"
                        .formatted(
                                row.get("subfleetName"),
                                row.get("scooters"),
                                row.get("uses"),
                                row.get("usedMinutes"),
                                row.get("revenueCents"),
                                row.get("finesPaidCents"),
                                row.get("finesOwedCents"),
                                row.get("refusedForLackOfScooters")))
                .toList();
    }

    private MvcTestResult pickUp(Resident resident, Scooter scooter, int minutes) {
        return mvc.post()
                .uri("/api/v1/uses")
                .header(HttpHeaders.AUTHORIZATION, residentAuthorization(resident))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"scooterId\": %d, \"durationMinutes\": %d}".formatted(scooter.getId(), minutes))
                .exchange();
    }

    /** BR12: the token of the resident (account saved on first use, issued at the clock). */
    private String residentAuthorization(Resident resident) {
        Account account = accounts.findByEmail(resident.getEmail())
                .orElseGet(() -> accounts.save(
                        Account.resident(resident.getId(), resident.getEmail(), null, clock.instant())));
        return tokens.forAccount(account);
    }

    private static void assertRefusedBy(MvcTestResult result, String rule) {
        assertThat(result)
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying("$.rule", v -> assertThat(v).asString().isEqualTo(rule));
    }

    /** A use returned {@code minutes} after it started, with its duration paid when it started. */
    private Use returnedUse(Scooter scooter, Instant startedAt, int minutes, long paidCents) {
        Use use = new Use(resident(scooter.getHub().getSubfleet()), scooter, startedAt, 60, paidCents, 20L);
        use.end(startedAt.plusSeconds(minutes * 60L), 0);
        Use saved = uses.save(use);
        payments.save(new Payment(saved, PaymentKind.USE, paidCents, PaymentStatus.PAID, startedAt));
        return saved;
    }

    private Scooter scooter(Hub hub, String code) {
        return scooters.save(new Scooter("US15-" + code, hub, ScooterStatus.AVAILABLE));
    }

    private Resident resident(Subfleet subfleet) {
        residentNumber++;
        return residents.save(new Resident(
                "Residente " + residentNumber, "residente." + residentNumber + ".us15@exemplo.pt", subfleet));
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private static Instant at(int year, int month, int day, int hour, int minute) {
        return at(year, month, day, hour, minute, 0);
    }

    private static Instant at(int year, int month, int day, int hour, int minute, int second) {
        return LocalDateTime.of(year, month, day, hour, minute, second).atZone(LISBON).toInstant();
    }
}
