package community.common.support;

/**
 * 위경도 기반 직선 거리(Haversine) 계산 공통 유틸리티.
 */
public final class GeoDistanceUtils {
    public static final double EARTH_RADIUS_KM = 6371.0;

    private GeoDistanceUtils() {
    }

    public static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2.0) * Math.sin(dLng / 2.0);
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
        return EARTH_RADIUS_KM * c;
    }

    public static Double roundedDistanceKm(double lat1, double lng1, Double lat2, Double lng2) {
        if (lat2 == null || lng2 == null) {
            return null;
        }
        return Math.round(distanceKm(lat1, lng1, lat2, lng2) * 1000d) / 1000d;
    }
}
