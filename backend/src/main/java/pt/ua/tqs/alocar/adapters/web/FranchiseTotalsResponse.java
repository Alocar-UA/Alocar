package pt.ua.tqs.alocar.adapters.web;

import pt.ua.tqs.alocar.domain.FranchiseTotals;

/**
 * US17: one franchise of the network, its subfleets added up. {@code subfleets} and {@code scooters}
 * are the counts now; the rest is for the period, as in {@link SubfleetIndicatorsResponse}.
 */
public record FranchiseTotalsResponse(
        Long franchiseId,
        String city,
        long subfleets,
        long scooters,
        long uses,
        long usedMinutes,
        long revenueCents,
        long finesPaidCents,
        long finesOwedCents,
        long refusedForLackOfScooters) {

    static FranchiseTotalsResponse from(FranchiseTotals franchise) {
        return new FranchiseTotalsResponse(
                franchise.franchiseId(),
                franchise.city(),
                franchise.subfleets(),
                franchise.scooters(),
                franchise.uses(),
                franchise.usedMinutes(),
                franchise.revenueCents(),
                franchise.finesPaidCents(),
                franchise.finesOwedCents(),
                franchise.refusedForLackOfScooters());
    }
}
