package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** US07: what is wrong with the scooter; the resident who reports it comes from the token (BR12). */
public record ReportFaultRequest(@NotBlank @Size(max = 500) String description) {

    /** Trims the description before validation, as the ticket stores it. */
    public ReportFaultRequest {
        description = description == null ? null : description.strip();
    }
}
