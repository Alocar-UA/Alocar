package pt.ua.tqs.alocar.adapters.web;

import java.time.Duration;
import java.time.Instant;
import pt.ua.tqs.alocar.domain.ReturnWarning;
import pt.ua.tqs.alocar.domain.Use;

public record UseResponse(
        Long id,
        Long residentId,
        Long scooterId,
        String scooterCode,
        Long hubId,
        Instant startedAt,
        int durationMinutes,
        Instant expectedEndAt,
        long amountPaidCents,
        Instant endedAt,
        Long lateMinutes,
        Long fineCents,
        boolean active,
        boolean hubClosesBeforeExpectedEnd,
        ReturnWarning returnWarning,
        boolean signalLost,
        boolean lost) {

    /**
     * US04: {@code signalLost} when the use ended because the scooter stopped sending its signal. US12: {@code lost}
     * when the franchisee declared the scooter lost. US05: {@code now} and {@code warningBefore} give the return warning at the time of the answer. */
    static UseResponse from(Use use, Instant now, Duration warningBefore) {
        Long lateMinutes = use.isActive() ? null : use.delayAt(use.getEndedAt()).toMinutes();
        return new UseResponse(
                use.getId(),
                use.getResident().getId(),
                use.getScooter().getId(),
                use.getScooter().getCode(),
                use.getHub().getId(),
                use.getStartedAt(),
                use.getDurationMinutes(),
                use.getExpectedEndAt(),
                use.getAmountPaidCents(),
                use.getEndedAt(),
                lateMinutes,
                use.getFineCents(),
                use.isActive(),
                use.hubClosesBeforeExpectedEnd(),
                use.returnWarningAt(now, warningBefore),
                use.isSignalLost(),
                use.isLost());
    }
}
