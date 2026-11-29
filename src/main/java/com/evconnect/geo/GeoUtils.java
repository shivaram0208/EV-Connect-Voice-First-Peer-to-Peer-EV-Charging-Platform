package com.evconnect.geo;

public final class GeoUtils {
    public static final double EARTH_RADIUS_KM = 6371.0088;

    private GeoUtils() {}

    /** Great-circle distance between two points using the Haversine formula. */
    public static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    /** Rough drive time: road distance is taken as 1.3x straight line; 30 km/h in town, 55 km/h on longer trips. */
    public static int estimateMinutes(double straightKm) {
        double roadKm = straightKm * 1.3;
        double speed = roadKm > 30 ? 55 : 30;
        return Math.max(1, (int) Math.round(roadKm / speed * 60));
    }
}
