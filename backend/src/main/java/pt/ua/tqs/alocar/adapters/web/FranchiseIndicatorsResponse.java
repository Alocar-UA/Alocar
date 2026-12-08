package pt.ua.tqs.alocar.adapters.web;

import java.time.LocalDate;
import java.util.List;
import pt.ua.tqs.alocar.application.FranchiseIndicators;

/** US15: the indicators of each subfleet of a franchise for the days from {@code from} to {@code to}. */
public record FranchiseIndicatorsResponse(
        Long franchiseId, LocalDate from, LocalDate to, List<SubfleetIndicatorsResponse> subfleets) {

    static FranchiseIndicatorsResponse from(FranchiseIndicators indicators) {
        return new FranchiseIndicatorsResponse(
                indicators.franchiseId(),
                indicators.period().from(),
                indicators.period().to(),
                indicators.subfleets().stream().map(SubfleetIndicatorsResponse::from).toList());
    }
}
