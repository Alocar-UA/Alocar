package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.constraints.NotNull;

/** US11: the hub of the same franchise the scooter moves to (BR1). */
public record TransferScooterRequest(@NotNull Long hubId) {}
