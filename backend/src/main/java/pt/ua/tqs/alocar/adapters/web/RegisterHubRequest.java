package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** US11: a new hub of the subfleet; a negative capacity is refused by the hub itself. */
public record RegisterHubRequest(
        @NotBlank @Size(max = 100) String name, @NotBlank @Size(max = 50) String block, @NotNull Integer capacity) {}
