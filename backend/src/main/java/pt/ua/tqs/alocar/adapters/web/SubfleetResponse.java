package pt.ua.tqs.alocar.adapters.web;

import pt.ua.tqs.alocar.domain.Subfleet;

/**
 * A subfleet as the franchisee sees it. It says whether the join link is active but not its token:
 * only creating the subfleet or replacing the link returns the token.
 */
public record SubfleetResponse(Long id, Long franchiseId, String name, boolean joinLinkActive) {

    static SubfleetResponse from(Subfleet subfleet) {
        return new SubfleetResponse(
                subfleet.getId(), subfleet.getFranchise().getId(), subfleet.getName(), subfleet.isJoinLinkActive());
    }
}
