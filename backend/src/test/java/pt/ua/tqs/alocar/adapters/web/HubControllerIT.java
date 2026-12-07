package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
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

/**
 * Full stack test: HTTP layer + service + JPA + Flyway migrations on a real PostgreSQL container.
 * Tests that change the seeded hubs' hours or start uses put them back afterwards.
 */
/*
 * Its own Spring context, so its own database: the Cucumber scenarios share the context of the other
 * ITs and create hubs they do not remove, and these tests list the seeded hubs exactly.
 */
@SpringBootTest(properties = "alocar.test.context=hub-controller-it")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class, TestTokens.class})
class HubControllerIT {

    private static final String WEEKDAYS_8_TO_20 =
            """
            {"openDays": ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY"],
             "openingTime": "08:00", "closingTime": "20:00"}""";

    private static final String EVERY_DAY_7_TO_20 = everyDay("\"07:00\"", "\"20:00\"");
    private static final String EVERY_DAY_7_TO_23 = everyDay("\"07:00\"", "\"23:00\"");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TestTokens tokens;

    private long hubA;

    @BeforeEach
    void setUp() {
        clock.setLocal(2026, 11, 23, 10, 0);
        hubA = id("SELECT id FROM hubs WHERE name = 'Hub Bloco A'");
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM payments");
        jdbc.update("DELETE FROM uses");
        jdbc.update("UPDATE scooters SET status = 'AVAILABLE' WHERE status = 'IN_USE'");
        jdbc.update("UPDATE hubs SET open_days = 127, opening_time = '07:00', closing_time = '23:00'"
                + " WHERE name IN ('Hub Bloco A', 'Hub Bloco B')");
    }

    @Test
    @Requirement("SCRUM-90")
    void listHubsReturnsSeededHubsOrderedByName() {
        assertThat(mvc.get().uri("/api/v1/hubs").header(HttpHeaders.AUTHORIZATION, tokens.manager()))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$[*].name")
                .asArray()
                .containsExactly("Hub Bloco A", "Hub Bloco B", "Hub Garagem Central");
    }

    @Test
    @Requirement("SCRUM-90")
    void listHubsShowsOpeningHoursAndFreeScooters() {
        assertThat(mvc.get().uri("/api/v1/hubs").header(HttpHeaders.AUTHORIZATION, tokens.manager()))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$[0].openingTime", v -> assertThat(v).asString().isEqualTo("07:00:00"))
                .hasPathSatisfying("$[0].closingTime", v -> assertThat(v).asString().isEqualTo("23:00:00"))
                // Hub Bloco A has TR-001 and TR-002 free; TR-003 is in maintenance.
                .hasPathSatisfying("$[0].availableScooters", v -> assertThat(v).asNumber().isEqualTo(2));
    }

    @Test
    @Requirement("SCRUM-97")
    void seededHubsOpenEveryDay() {
        assertThat(mvc.get().uri("/api/v1/hubs").header(HttpHeaders.AUTHORIZATION, tokens.manager()))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$[0].openDays")
                .asArray()
                .containsExactly("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY");
    }

    @Test
    @Requirement("SCRUM-97")
    void managerSetsTheOpeningDaysAndHours() {
        assertThat(putOpeningHours(hubA, WEEKDAYS_8_TO_20))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.openingTime", v -> assertThat(v).asString().isEqualTo("08:00:00"))
                .hasPathSatisfying("$.closingTime", v -> assertThat(v).asString().isEqualTo("20:00:00"))
                .hasPathSatisfying("$.openDays.length()", v -> assertThat(v).asNumber().isEqualTo(5))
                .hasPathSatisfying("$.availableScooters", v -> assertThat(v).asNumber().isEqualTo(2));

        assertThat(mvc.get().uri("/api/v1/hubs").header(HttpHeaders.AUTHORIZATION, tokens.manager()))
                .bodyJson()
                .extractingPath("$[0].openDays")
                .asArray()
                .containsExactly("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY");
        assertThat(jdbc.queryForObject("SELECT open_days FROM hubs WHERE id = ?", Integer.class, hubA))
                .isEqualTo(31);
    }

    @Test
    @Requirement("SCRUM-97")
    void managerSetsTheHubAlwaysOpen() {
        assertThat(putOpeningHours(hubA, everyDay("null", "null")))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.openingTime", v -> assertThat(v).isNull())
                .hasPathSatisfying("$.closingTime", v -> assertThat(v).isNull())
                .hasPathSatisfying("$.openDays.length()", v -> assertThat(v).asNumber().isEqualTo(7));
    }

    @Test
    @Requirement("SCRUM-97")
    void invalidHoursAreRefusedWith400AndTheOldOnesKept() {
        assertThat(putOpeningHours(hubA, everyDay("\"07:10\"", "\"20:00\"")))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .hasPathSatisfying(
                        "$.detail", v -> assertThat(v).asString().contains("blocos de 15 minutos"));
        assertThat(putOpeningHours(hubA, everyDay("\"20:00\"", "\"08:00\""))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(putOpeningHours(hubA, everyDay("\"08:00\"", "null"))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(putOpeningHours(hubA, "{\"openDays\": [], \"openingTime\": null, \"closingTime\": null}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(putOpeningHours(hubA, "{\"openDays\": [\"FUNDAY\"], \"openingTime\": null, \"closingTime\": null}"))
                .hasStatus(HttpStatus.BAD_REQUEST);

        assertThat(jdbc.queryForObject("SELECT open_days FROM hubs WHERE id = ?", Integer.class, hubA))
                .isEqualTo(127);
        assertThat(jdbc.queryForObject("SELECT closing_time::text FROM hubs WHERE id = ?", String.class, hubA))
                .isEqualTo("23:00:00");
    }

    @Test
    @Requirement("SCRUM-97")
    void changingTheHoursOfAnUnknownHubGives404() {
        assertThat(putOpeningHours(999_999L, WEEKDAYS_8_TO_20)).hasStatus(HttpStatus.NOT_FOUND);
    }

    /** UC6: the use in progress is warned, but it is not affected and can still be returned. */
    @Test
    @Requirement("SCRUM-97")
    void activeUseIsWarnedWhenTheHubNowClosesEarlierAndIsStillReturned() {
        long useId = useOfTiagoFrom1800To2200();
        clock.setLocal(2026, 11, 23, 19, 0);

        assertThat(putOpeningHours(hubA, EVERY_DAY_7_TO_20)).hasStatus(HttpStatus.OK);
        assertThat(closingWarning(useId)).isTrue();

        clock.setLocal(2026, 11, 23, 21, 0);
        assertThat(mvc.post()
                        .uri("/api/v1/uses/{id}/return", useId)
                        .header(HttpHeaders.AUTHORIZATION, tiagoToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubId\": " + hubA + "}"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.active", v -> assertThat(v).asBoolean().isFalse());
    }

    @Test
    @Requirement("SCRUM-97")
    void warningIsRemovedWhenTheHoursCoverTheUseAgain() {
        long useId = useOfTiagoFrom1800To2200();
        clock.setLocal(2026, 11, 23, 19, 0);
        assertThat(putOpeningHours(hubA, EVERY_DAY_7_TO_20)).hasStatus(HttpStatus.OK);
        assertThat(closingWarning(useId)).isTrue();

        assertThat(putOpeningHours(hubA, EVERY_DAY_7_TO_23)).hasStatus(HttpStatus.OK);

        assertThat(closingWarning(useId)).isFalse();
    }

    /** Tiago picks up TR-001 at Hub Bloco A on Monday at 18:00 for 240 minutes. */
    private long useOfTiagoFrom1800To2200() {
        clock.setLocal(2026, 11, 23, 18, 0);
        long tiago = id("SELECT id FROM residents WHERE name = 'Tiago Mendes'");
        long tr001 = id("SELECT id FROM scooters WHERE code = 'TR-001'");
        MvcTestResult started = mvc.post()
                .uri("/api/v1/uses")
                .header(HttpHeaders.AUTHORIZATION, tiagoToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"scooterId\": %d, \"durationMinutes\": 240}".formatted(tr001))
                .exchange();
        assertThat(started)
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                .hasPathSatisfying("$.hubClosesBeforeExpectedEnd", v -> assertThat(v).asBoolean().isFalse());
        return id("SELECT id FROM uses WHERE resident_id = " + tiago);
    }

    /** BR12: Tiago's token, issued at the test clock's current time. */
    private String tiagoToken() {
        return tokens.resident(
                jdbc.queryForObject("SELECT email FROM residents WHERE name = 'Tiago Mendes'", String.class));
    }

    private boolean closingWarning(long useId) {
        MvcTestResult use = mvc.get()
                .uri("/api/v1/uses/{id}", useId)
                .header(HttpHeaders.AUTHORIZATION, tiagoToken())
                .exchange();
        assertThat(use).hasStatus(HttpStatus.OK);
        Boolean warning = jdbc.queryForObject(
                "SELECT hub_closes_before_expected_end FROM uses WHERE id = ?", Boolean.class, useId);
        assertThat(use)
                .bodyJson()
                .hasPathSatisfying("$.hubClosesBeforeExpectedEnd", v -> assertThat(v).asBoolean().isEqualTo(warning));
        return warning;
    }

    private MvcTestResult putOpeningHours(long hubId, String body) {
        return mvc.put()
                .uri("/api/v1/hubs/{id}/opening-hours", hubId)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, tokens.manager())
                .content(body)
                .exchange();
    }

    private static String everyDay(String opening, String closing) {
        return """
                {"openDays": ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY"],
                 "openingTime": %s, "closingTime": %s}"""
                .formatted(opening, closing);
    }

    private long id(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        assertThat(value).isNotNull();
        return value;
    }
}
