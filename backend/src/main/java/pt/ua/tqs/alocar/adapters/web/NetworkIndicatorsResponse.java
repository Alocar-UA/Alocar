package pt.ua.tqs.alocar.adapters.web;

import java.time.LocalDate;
import java.util.List;
import pt.ua.tqs.alocar.application.NetworkIndicators;

/** US17: every franchise of the network, by city, for the days from {@code from} to {@code to}. */
public record NetworkIndicatorsResponse(LocalDate from, LocalDate to, List<FranchiseTotalsResponse> franchises) {

    static NetworkIndicatorsResponse from(NetworkIndicators network) {
        return new NetworkIndicatorsResponse(
                network.period().from(),
                network.period().to(),
                network.franchises().stream().map(FranchiseTotalsResponse::from).toList());
    }
}
