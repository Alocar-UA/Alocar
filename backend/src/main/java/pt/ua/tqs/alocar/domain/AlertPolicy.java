package pt.ua.tqs.alocar.domain;

/**
 * US12 (BR10, revised): when a reading raises an alert. Above the speed limit the scooter is speeding;
 * an available scooter farther from its hub than the radius may have been stolen. Both limits are
 * decided by the PO on 13/12/2026 (alocar.telemetry.speeding-threshold-kmh and alocar.telemetry.hub-radius-meters).
 */
public record AlertPolicy(double speedingThresholdKmh, double hubRadiusMeters) {

    public AlertPolicy {
        if (speedingThresholdKmh <= 0 || hubRadiusMeters <= 0) {
            throw new IllegalArgumentException("The speed limit and the hub radius must be positive");
        }
    }

    /** Strictly above the limit; a reading without speed is not speeding. */
    public boolean isSpeeding(Double speedKmh) {
        return speedKmh != null && speedKmh > speedingThresholdKmh;
    }

    /** Strictly beyond the radius; exactly on it the scooter is still at its hub. */
    public boolean isAwayFromHub(double distanceMeters) {
        return distanceMeters > hubRadiusMeters;
    }
}
