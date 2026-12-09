package pt.ua.tqs.alocar.domain;

/** Scooter life cycle states implemented so far (Product Specs, section 3.3). */
public enum ScooterStatus {
    AVAILABLE,
    IN_USE,
    MAINTENANCE,
    /** US12 (BR10): available but seen away from its hub; it cannot be picked up until it is back. */
    POSSIBLE_THEFT,
    /** US12 (BR10): lost; it no longer takes part in the fleet. */
    RETIRED
}
