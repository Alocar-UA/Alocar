package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** US07: who reports the fault and what is wrong with the scooter. */
public record ReportFaultRequest(@NotNull Long residentId, @NotBlank @Size(max = 500) String description) {

    /** Trims the description before validation, as the ticket stores it. */
    public ReportFaultRequest {
        description = description == null ? null : description.strip();
    }
}
