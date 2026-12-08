package pt.ua.tqs.alocar.domain;

/** US12 (BR10): a position on the Earth, in decimal degrees (WGS 84, as the telemetry sends it). */
public record GeoPoint(double latitude, double longitude) {

    /** Mean radius of the Earth used for distances (a sphere is accurate enough for 50 m). */
    private static final double EARTH_RADIUS_METERS = 6_371_000;

    public GeoPoint {
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new IllegalArgumentException("Position outside the Earth: " + latitude + ", " + longitude);
        }
    }

    /** Great-circle distance (haversine) to another position, in meters. */
    public double distanceMetersTo(GeoPoint other) {
        double lat1 = Math.toRadians(latitude);
        double lat2 = Math.toRadians(other.latitude);
        double dLat = lat2 - lat1;
        double dLon = Math.toRadians(other.longitude - longitude);
        double h = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(lat1) * Math.cos(lat2) * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * EARTH_RADIUS_METERS * Math.atan2(Math.sqrt(h), Math.sqrt(1 - h));
    }
}
