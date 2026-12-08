package pt.ua.tqs.alocar.adapters.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import pt.ua.tqs.alocar.domain.Subfleet;

/**
 * A subfleet. It always says whether the join link is active. The token of an active link is only
 * included for whoever shares it (the subfleet's manager and its franchisee, US08); lists and the
 * franchisor never get it, and the field is then left out.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SubfleetResponse(Long id, Long franchiseId, String name, boolean joinLinkActive, String joinToken) {

    static SubfleetResponse from(Subfleet subfleet) {
        return new SubfleetResponse(
                subfleet.getId(),
                subfleet.getFranchise().getId(),
                subfleet.getName(),
                subfleet.isJoinLinkActive(),
                null);
    }

    /** With the token of the join link when the link is active (a disabled link cannot be shared). */
    static SubfleetResponse withJoinToken(Subfleet subfleet) {
        return new SubfleetResponse(
                subfleet.getId(),
                subfleet.getFranchise().getId(),
                subfleet.getName(),
                subfleet.isJoinLinkActive(),
                subfleet.isJoinLinkActive() ? subfleet.getJoinToken() : null);
    }
}
