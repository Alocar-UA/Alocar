package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.InvalidPeriodException;
import pt.ua.tqs.alocar.domain.ReportPeriod;
import pt.ua.tqs.alocar.domain.SubfleetIndicators;
import pt.ua.tqs.alocar.domain.SubfleetIndicatorsRepository;

@ExtendWith(MockitoExtension.class)
class IndicatorsServiceTest {

    private static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");
    private static final Instant NOW = Instant.parse("2026-11-23T10:20:00Z");

    @Mock
    private FranchiseRepository franchiseRepository;

    @Mock
    private SubfleetIndicatorsRepository indicatorsRepository;

    private IndicatorsService service;

    @BeforeEach
    void setUp() {
        service = new IndicatorsService(franchiseRepository, indicatorsRepository, Clock.fixed(NOW, LISBON));
        lenient().when(franchiseRepository.existsById(1L)).thenReturn(true);
    }

    /** October starts in summer time and ends in winter time, so its ends are 23:00 and 00:00 UTC. */
    @Test
    @Requirement("SCRUM-103")
    void readsEachSubfleetOfTheFranchiseFromTheFirstMidnightToTheMidnightAfterTheLastDay() {
        SubfleetIndicators riaNova = mock(SubfleetIndicators.class);
        when(indicatorsRepository.findByFranchise(
                        1L, Instant.parse("2026-09-30T23:00:00Z"), Instant.parse("2026-11-01T00:00:00Z"), NOW))
                .thenReturn(List.of(riaNova));

        FranchiseIndicators indicators = service.ofFranchise(1L, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));

        assertThat(indicators.franchiseId()).isEqualTo(1L);
        assertThat(indicators.period())
                .isEqualTo(new ReportPeriod(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)));
        assertThat(indicators.subfleets()).containsExactly(riaNova);
    }

    @Test
    @Requirement("SCRUM-103")
    void withoutDatesItReadsTheMonthSoFar() {
        FranchiseIndicators indicators = service.ofFranchise(1L, null, null);

        assertThat(indicators.period()).isEqualTo(new ReportPeriod(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 23)));
        verify(indicatorsRepository)
                .findByFranchise(1L, Instant.parse("2026-11-01T00:00:00Z"), Instant.parse("2026-11-24T00:00:00Z"), NOW);
    }

    @Test
    @Requirement("SCRUM-103")
    void unknownFranchiseIsNotFound() {
        when(franchiseRepository.existsById(9L)).thenReturn(false);

        assertThatThrownBy(() -> service.ofFranchise(9L, null, null)).isInstanceOf(NotFoundException.class);
        verifyNoInteractions(indicatorsRepository);
    }

    @Test
    @Requirement("SCRUM-103")
    void periodEndingBeforeItStartsIsRefusedWithoutReadingAnything() {
        assertThatThrownBy(() -> service.ofFranchise(1L, LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 9)))
                .isInstanceOf(InvalidPeriodException.class);
        verifyNoInteractions(indicatorsRepository);
    }
}
