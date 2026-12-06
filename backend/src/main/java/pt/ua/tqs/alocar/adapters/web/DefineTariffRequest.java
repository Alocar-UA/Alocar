package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import pt.ua.tqs.alocar.domain.Franchise;

/**
 * US14: the rates of a franchise, in whole euro cents. Read as decimals so that a fraction is
 * refused instead of being cut to a whole number.
 */
public record DefineTariffRequest(
        @NotNull @PositiveOrZero @Max(Franchise.MAX_RATE_CENTS) @Digits(integer = 5, fraction = 0)
                BigDecimal ratePerMinuteCents,
        @NotNull @PositiveOrZero @Max(Franchise.MAX_RATE_CENTS) @Digits(integer = 5, fraction = 0)
                BigDecimal finePerLateMinuteCents) {}
