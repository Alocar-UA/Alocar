package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** US11: a new hub of the subfleet, with room for 0 to 50 scooters (the hub checks it again). */
public record RegisterHubRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 50) String block,
        @NotNull
                @Min(value = 0, message = "A capacidade do hub não pode ser negativa")
                @Max(value = 50, message = "A capacidade do hub não pode passar de 50 trotinetes")
                Integer capacity) {}
