package pt.ua.tqs.alocar.adapters.web;

import java.time.Instant;
import pt.ua.tqs.alocar.application.AccountService.RegisteredFranchise;

/** US16: the new franchise and the activation token of its holder, returned only here. */
public record RegisteredFranchiseResponse(
        Long franchiseId, String city, String holderEmail, String activationToken, Instant activationExpiresAt) {

    static RegisteredFranchiseResponse from(RegisteredFranchise registered) {
        return new RegisteredFranchiseResponse(
                registered.franchise().getId(),
                registered.franchise().getCity(),
                registered.invitation().account().getEmail(),
                registered.invitation().activationToken(),
                registered.invitation().account().getActivationExpiresAt());
    }
}
