package pt.ua.tqs.alocar.adapters.web;

import java.time.Instant;
import pt.ua.tqs.alocar.application.Invitation;
import pt.ua.tqs.alocar.domain.Role;

/**
 * BR12: the invited account and its activation token, returned only here (the server keeps only
 * its hash). The frontend builds the link /ativar?token=... from it.
 */
public record InvitationResponse(
        Long accountId, String email, Role role, String activationToken, Instant activationExpiresAt) {

    static InvitationResponse from(Invitation invitation) {
        return new InvitationResponse(
                invitation.account().getId(),
                invitation.account().getEmail(),
                invitation.account().getRole(),
                invitation.activationToken(),
                invitation.account().getActivationExpiresAt());
    }
}
