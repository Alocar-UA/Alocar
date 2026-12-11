package pt.ua.tqs.alocar.domain;

import java.util.List;

/**
 * UC7 / US17: one franchise of the network for a period, the sum of its subfleets' indicators (US15),
 * so the franchisor can compare the franchises side by side. Amounts are in cents.
 */
public record FranchiseTotals(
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

    /** Adds up the subfleets of the franchise; a franchise without subfleets has zeros. */
    public static FranchiseTotals of(Franchise franchise, List<SubfleetIndicators> subfleets) {
        return new FranchiseTotals(
                franchise.getId(),
                franchise.getCity(),
                subfleets.size(),
                subfleets.stream().mapToLong(SubfleetIndicators::getScooters).sum(),
                subfleets.stream().mapToLong(SubfleetIndicators::getUses).sum(),
                subfleets.stream().mapToLong(SubfleetIndicators::getUsedMinutes).sum(),
                subfleets.stream().mapToLong(SubfleetIndicators::getRevenueCents).sum(),
                subfleets.stream().mapToLong(SubfleetIndicators::getFinesPaidCents).sum(),
                subfleets.stream().mapToLong(SubfleetIndicators::getFinesOwedCents).sum(),
                subfleets.stream().mapToLong(SubfleetIndicators::getRefusedForLackOfScooters).sum());
    }
}
