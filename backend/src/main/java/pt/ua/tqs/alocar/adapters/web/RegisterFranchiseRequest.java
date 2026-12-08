package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** US16: the city of the new franchise and the email of its holder (the franchisee). */
public record RegisterFranchiseRequest(
        @NotBlank(message = "A cidade é obrigatória")
                @Size(max = 100, message = "A cidade não pode ter mais de 100 caracteres")
                String city,
        @NotBlank(message = "O email do titular é obrigatório")
                @Email(message = "O email do titular é inválido")
                @Size(max = 254, message = "O email não pode ter mais de 254 caracteres")
                String holderEmail) {

    /** Trims the values before validation, as the franchise and the account store them. */
    public RegisterFranchiseRequest {
        city = city == null ? null : city.strip();
        holderEmail = holderEmail == null ? null : holderEmail.strip();
    }
}
