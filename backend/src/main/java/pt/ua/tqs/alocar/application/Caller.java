package pt.ua.tqs.alocar.application;

import pt.ua.tqs.alocar.domain.Role;

/**
 * BR12: who is calling a use case, with the scope of their role (own resident, subfleet or
 * franchise). The web layer builds it from the validated token; services never see the token.
 */
public record Caller(Long accountId, Role role, Long residentId, Long subfleetId, Long franchiseId) {}
