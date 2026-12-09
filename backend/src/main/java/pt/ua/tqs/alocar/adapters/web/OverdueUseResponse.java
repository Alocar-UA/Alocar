package pt.ua.tqs.alocar.adapters.web;

import java.time.Instant;
import pt.ua.tqs.alocar.application.OverdueUse;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Use;

/**
 * US12: a scooter a resident did not return. lostAt is null while it is only late («Não devolvida»);
 * once declared lost, lossFineWaivableUntil says until when the franchisee may waive the loss fine.
 */
public record OverdueUseResponse(
        Long useId,
        String residentName,
        Long scooterId,
        String scooterCode,
        ScooterStatus scooterStatus,
        Long hubId,
        String hubName,
        Instant expectedEndAt,
        long lateMinutes,
        Instant lostAt,
        Instant lossFineWaivableUntil) {

    static OverdueUseResponse from(OverdueUse overdue) {
        Use use = overdue.use();
        return new OverdueUseResponse(
                use.getId(),
                use.getResident().getName(),
                use.getScooter().getId(),
                use.getScooter().getCode(),
                use.getScooter().getStatus(),
                use.getHub().getId(),
                use.getHub().getName(),
                use.getExpectedEndAt(),
                overdue.lateMinutes(),
                use.getLostAt(),
                overdue.lossFineWaivableUntil());
    }
}
