package pt.ua.tqs.alocar.adapters.web;

import pt.ua.tqs.alocar.domain.Subfleet;

/** US10: the join link of a subfleet; residents sign up with its token (US01). */
public record JoinLinkResponse(Long subfleetId, String token, boolean active) {

    static JoinLinkResponse from(Subfleet subfleet) {
        return new JoinLinkResponse(subfleet.getId(), subfleet.getJoinToken(), subfleet.isJoinLinkActive());
    }
}
