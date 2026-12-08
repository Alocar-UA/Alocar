package pt.ua.tqs.alocar.adapters.web;

import java.time.Instant;
import pt.ua.tqs.alocar.adapters.security.IssuedToken;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.Role;

/** BR12: the JWT to send as "Authorization: Bearer …", when it expires, and the account's role and scope. */
public record LoginResponse(
        String token, Instant expiresAt, Role role, Long residentId, Long subfleetId, Long franchiseId) {

    static LoginResponse from(IssuedToken issued, Account account) {
        return new LoginResponse(
                issued.token(),
                issued.expiresAt(),
                account.getRole(),
                account.getResidentId(),
                account.getSubfleetId(),
                account.getFranchiseId());
    }
}
