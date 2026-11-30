package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** US10: the name of the client residence or condominium. */
public record CreateSubfleetRequest(@NotBlank @Size(max = 100) String name) {

    /** Trims the name before validation, as the subfleet stores it. */
    public CreateSubfleetRequest {
        name = name == null ? null : name.strip();
    }
}
