package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** US03. BR12: the resident is the one in the token, never a field of the request. */
public record StartUseRequest(@NotNull Long scooterId, @NotNull @Positive Integer durationMinutes) {}
