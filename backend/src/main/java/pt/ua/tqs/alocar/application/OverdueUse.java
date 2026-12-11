package pt.ua.tqs.alocar.application;

import java.time.Instant;
import pt.ua.tqs.alocar.domain.Use;

/**
 * US12: a use in the franchisee's alert list. Either not returned yet (it may be declared lost),
 * declared lost and its loss fine still waivable until {@code lossFineWaivableUntil} (null otherwise), or
 * (SCRUM-1019) its loss fine already waived ({@code lossFineWaived}) while the scooter waits for a place at
 * its hub. {@code lateMinutes} counts until now, or until it was declared lost.
 */
public record OverdueUse(Use use, long lateMinutes, Instant lossFineWaivableUntil, boolean lossFineWaived) {}
