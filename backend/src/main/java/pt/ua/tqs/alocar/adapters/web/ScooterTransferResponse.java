package pt.ua.tqs.alocar.adapters.web;

import java.time.Instant;
import pt.ua.tqs.alocar.domain.ScooterTransfer;

/** US11: one transfer of a scooter between hubs of the same franchise. */
public record ScooterTransferResponse(
        Long id,
        Long scooterId,
        String scooterCode,
        Long fromHubId,
        String fromHubName,
        Long toHubId,
        String toHubName,
        Instant transferredAt) {

    static ScooterTransferResponse from(ScooterTransfer transfer) {
        return new ScooterTransferResponse(
                transfer.getId(),
                transfer.getScooter().getId(),
                transfer.getScooter().getCode(),
                transfer.getFromHub().getId(),
                transfer.getFromHub().getName(),
                transfer.getToHub().getId(),
                transfer.getToHub().getName(),
                transfer.getTransferredAt());
    }
}
