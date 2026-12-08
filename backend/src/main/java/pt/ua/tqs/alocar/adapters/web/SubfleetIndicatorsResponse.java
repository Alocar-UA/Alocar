package pt.ua.tqs.alocar.adapters.web;

import pt.ua.tqs.alocar.domain.SubfleetIndicators;

/**
 * US15: one subfleet. {@code scooters} is the count now; the rest is for the period: uses started, their
 * minutes, durations paid, late fines paid and owed (in cents), and pick-ups refused because the chosen
 * scooter was no longer available.
 */
public record SubfleetIndicatorsResponse(
        Long subfleetId,
        String subfleetName,
        long scooters,
        long uses,
        long usedMinutes,
        long revenueCents,
        long finesPaidCents,
        long finesOwedCents,
        long refusedForLackOfScooters) {

    static SubfleetIndicatorsResponse from(SubfleetIndicators subfleet) {
        return new SubfleetIndicatorsResponse(
                subfleet.getSubfleetId(),
                subfleet.getSubfleetName(),
                subfleet.getScooters(),
                subfleet.getUses(),
                subfleet.getUsedMinutes(),
                subfleet.getRevenueCents(),
                subfleet.getFinesPaidCents(),
                subfleet.getFinesOwedCents(),
                subfleet.getRefusedForLackOfScooters());
    }
}
