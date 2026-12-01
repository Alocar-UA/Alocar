package pt.ua.tqs.alocar.adapters.web;

import pt.ua.tqs.alocar.domain.Franchise;

/** A franchise of the network: one city. */
public record FranchiseResponse(Long id, String city) {

    static FranchiseResponse from(Franchise franchise) {
        return new FranchiseResponse(franchise.getId(), franchise.getCity());
    }
}
