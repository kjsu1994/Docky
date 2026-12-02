package community.common.location;

public final class GeoSearchBounds {
    private static final double KM_PER_DEGREE = 111.0d;
    private static final double MIN_LATITUDE = -90.0d;
    private static final double MAX_LATITUDE = 90.0d;
    private static final double MIN_LONGITUDE = -180.0d;
    private static final double MAX_LONGITUDE = 180.0d;
    private static final double MIN_ABS_LATITUDE_COSINE = 1.0E-6d;

    private final double minLatitude;
    private final double maxLatitude;
    private final double minLongitude;
    private final double maxLongitude;

    private GeoSearchBounds(double minLatitude,
                            double maxLatitude,
                            double minLongitude,
                            double maxLongitude) {
        this.minLatitude = minLatitude;
        this.maxLatitude = maxLatitude;
        this.minLongitude = minLongitude;
        this.maxLongitude = maxLongitude;
    }

    public static GeoSearchBounds from(double latitude, double longitude, double radiusKm) {
        double safeRadiusKm = Math.max(0.0d, radiusKm);
        double latitudeRange = safeRadiusKm / KM_PER_DEGREE;
        double minLatitude = clamp(latitude - latitudeRange, MIN_LATITUDE, MAX_LATITUDE);
        double maxLatitude = clamp(latitude + latitudeRange, MIN_LATITUDE, MAX_LATITUDE);

        double absLatitudeCosine = Math.abs(Math.cos(Math.toRadians(latitude)));
        if (absLatitudeCosine < MIN_ABS_LATITUDE_COSINE) {
            return new GeoSearchBounds(minLatitude, maxLatitude, MIN_LONGITUDE, MAX_LONGITUDE);
        }

        double longitudeRange = safeRadiusKm / (KM_PER_DEGREE * absLatitudeCosine);
        double minLongitude = clamp(longitude - longitudeRange, MIN_LONGITUDE, MAX_LONGITUDE);
        double maxLongitude = clamp(longitude + longitudeRange, MIN_LONGITUDE, MAX_LONGITUDE);
        return new GeoSearchBounds(minLatitude, maxLatitude, minLongitude, maxLongitude);
    }

    public double getMinLatitude() {
        return minLatitude;
    }

    public double getMaxLatitude() {
        return maxLatitude;
    }

    public double getMinLongitude() {
        return minLongitude;
    }

    public double getMaxLongitude() {
        return maxLongitude;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
