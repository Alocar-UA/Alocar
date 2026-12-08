package pt.ua.tqs.alocar.adapters.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * US01: the token comes from the residence's join link; the email identifies the account. BR12: the
 * password is only required here; its rules (and their messages) are those of the password policy.
 */
public record SignUpRequest(
        @NotBlank String joinToken,
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull String password) {

    /**
     * Trims name and email before validation, so " marta@exemplo.pt" is a valid email. The password is
     * kept exactly as typed.
     */
    public SignUpRequest {
        name = name == null ? null : name.strip();
        email = email == null ? null : email.strip();
    }

    /** Keeps the join token and the password out of logs. */
    @Override
    public String toString() {
        return "SignUpRequest[joinToken=***, name=" + name + ", email=" + email + ", password=***]";
    }
}
