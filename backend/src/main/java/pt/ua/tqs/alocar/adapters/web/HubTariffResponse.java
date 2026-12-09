package pt.ua.tqs.alocar.adapters.web;

import pt.ua.tqs.alocar.domain.Tariff;

/**
 * US03: the tariff of the uses that start now at a hub (BR4 price, BR8 fine), so the resident sees what
 * they pay before picking up. Amounts in euro cents.
 */
public record HubTariffResponse(
        Long hubId,
        long ratePerMinuteCents,
        long finePerLateMinuteCents,
        long fineThresholdMinutes,
        int minDurationMinutes,
        int maxDurationMinutes) {

    static HubTariffResponse from(Long hubId, Tariff tariff) {
        return new HubTariffResponse(
                hubId,
                tariff.ratePerMinuteCents(),
                tariff.finePerLateMinuteCents(),
                tariff.fineThreshold().toMinutes(),
                tariff.minDurationMinutes(),
                tariff.maxDurationMinutes());
    }
}
