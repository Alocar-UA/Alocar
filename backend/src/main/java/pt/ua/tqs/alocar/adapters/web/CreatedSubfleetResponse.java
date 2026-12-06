package pt.ua.tqs.alocar.adapters.web;

import pt.ua.tqs.alocar.domain.Subfleet;

/** US10: the subfleet just created, with the token of its join link for the franchisee to send. */
public record CreatedSubfleetResponse(
        Long id, Long franchiseId, String name, String joinToken, boolean joinLinkActive) {

    static CreatedSubfleetResponse from(Subfleet subfleet) {
        return new CreatedSubfleetResponse(
                subfleet.getId(),
                subfleet.getFranchise().getId(),
                subfleet.getName(),
                subfleet.getJoinToken(),
                subfleet.isJoinLinkActive());
    }
}
