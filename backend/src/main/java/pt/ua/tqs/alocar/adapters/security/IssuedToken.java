package pt.ua.tqs.alocar.adapters.security;

import java.time.Instant;

/** A signed JWT and the moment it stops being accepted. */
public record IssuedToken(String token, Instant expiresAt) {}
