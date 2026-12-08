package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** BR12: the email of the invited franchisee or manager. */
public record InviteRequest(
        @NotBlank(message = "O email é obrigatório")
                @Email(message = "O email é inválido")
                @Size(max = 254, message = "O email não pode ter mais de 254 caracteres")
                String email) {

    /** Trims the email before validation, as the account stores it. */
    public InviteRequest {
        email = email == null ? null : email.strip();
    }
}
