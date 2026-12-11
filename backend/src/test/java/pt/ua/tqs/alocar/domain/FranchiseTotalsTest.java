package pt.ua.tqs.alocar.domain;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class FranchiseTotalsTest {

    @Test
    @Requirement("SCRUM-105")
    void aFranchiseAddsUpItsSubfleets() {
        Franchise lagoaSerena = franchise(7L, "Lagoa Serena");
        List<SubfleetIndicators> subfleets = List.of(
                new Row(1L, "Residência Maré", 3, 4, 95, 475, 120, 0, 1),
                new Row(2L, "Condomínio Azinhaga", 2, 1, 30, 150, 0, 60, 2));

        assertThat(FranchiseTotals.of(lagoaSerena, subfleets))
                .isEqualTo(new FranchiseTotals(7L, "Lagoa Serena", 2, 5, 5, 125, 625, 120, 60, 3));
    }

    @Test
    @Requirement("SCRUM-105")
    void aFranchiseWithoutSubfleetsHasAllZeros() {
        assertThat(FranchiseTotals.of(franchise(8L, "Vila Ventosa"), List.of()))
                .isEqualTo(new FranchiseTotals(8L, "Vila Ventosa", 0, 0, 0, 0, 0, 0, 0, 0));
    }

    private static Franchise franchise(Long id, String city) {
        Franchise franchise = new Franchise(city);
        ReflectionTestUtils.setField(franchise, "id", id);
        return franchise;
    }

    private record Row(
            Long subfleetId,
            String subfleetName,
            long scooters,
            long uses,
            long usedMinutes,
            long revenueCents,
            long finesPaidCents,
            long finesOwedCents,
            long refusedForLackOfScooters)
            implements SubfleetIndicators {

        @Override
        public Long getSubfleetId() {
            return subfleetId;
        }

        @Override
        public String getSubfleetName() {
            return subfleetName;
        }

        @Override
        public long getScooters() {
            return scooters;
        }

        @Override
        public long getUses() {
            return uses;
        }

        @Override
        public long getUsedMinutes() {
            return usedMinutes;
        }

        @Override
        public long getRevenueCents() {
            return revenueCents;
        }

        @Override
        public long getFinesPaidCents() {
            return finesPaidCents;
        }

        @Override
        public long getFinesOwedCents() {
            return finesOwedCents;
        }

        @Override
        public long getRefusedForLackOfScooters() {
            return refusedForLackOfScooters;
        }
    }
}
