package pt.ua.tqs.alocar.adapters.web;

import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.Role;

/**
 * BR12: the account behind the token. scopeName is the resident's name, the subfleet's name, the
 * franchise's city or «Rede Alocar», for the frontend to show.
 */
public record MeResponse(
        Long accountId,
        String email,
        Role role,
        Long residentId,
        Long subfleetId,
        Long franchiseId,
        String scopeName) {

    static MeResponse from(Account account, String scopeName) {
        return new MeResponse(
                account.getId(),
                account.getEmail(),
                account.getRole(),
                account.getResidentId(),
                account.getSubfleetId(),
                account.getFranchiseId(),
                scopeName);
    }
}
