package pt.ua.tqs.alocar.adapters.web;

import pt.ua.tqs.alocar.domain.Tariff;

/** The rates of a franchise, in euro cents. */
public record TariffResponse(Long franchiseId, long ratePerMinuteCents, long finePerLateMinuteCents) {

    static TariffResponse from(Long franchiseId, Tariff tariff) {
        return new TariffResponse(franchiseId, tariff.ratePerMinuteCents(), tariff.finePerLateMinuteCents());
    }
}
