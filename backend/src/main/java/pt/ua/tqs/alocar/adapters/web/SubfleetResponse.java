package pt.ua.tqs.alocar.adapters.web;

import pt.ua.tqs.alocar.domain.Subfleet;

/** A subfleet as the franchisee sees it, with the token of its join link. */
public record SubfleetResponse(Long id, Long franchiseId, String name, String joinToken, boolean joinLinkActive) {

    static SubfleetResponse from(Subfleet subfleet) {
        return new SubfleetResponse(
                subfleet.getId(),
                subfleet.getFranchise().getId(),
                subfleet.getName(),
                subfleet.getJoinToken(),
                subfleet.isJoinLinkActive());
    }
}
