package pt.ua.tqs.alocar.domain;

/**
 * UC7 / US15: what the franchisee sees about one subfleet for a period. Uses count by the day they
 * started and money by the day it was charged; amounts are in cents.
 */
public interface SubfleetIndicators {

    Long getSubfleetId();

    String getSubfleetName();

    /** Scooters at the subfleet's hubs now, whatever their state. */
    long getScooters();

    /** Uses started in the period at the subfleet's hubs. */
    long getUses();

    /** Whole minutes those uses lasted: until the return, or until now while still in use. */
    long getUsedMinutes();

    /** Durations paid in the period. */
    long getRevenueCents();

    /** Late fines charged in the period (BR8). */
    long getFinesPaidCents();

    /** Late fines whose charge was declined in the period: still owed. */
    long getFinesOwedCents();

    /** Pick-ups refused in the period because the chosen scooter was no longer available. */
    long getRefusedForLackOfScooters();
}
