package com.locator.location.estimation;

public final class GeoMath {

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    private GeoMath() {
    }

    public record ProjectionResult(double latitude, double longitude, double distanceMeters) {}

    public static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2.0) * Math.sin(dLon / 2.0);
        return EARTH_RADIUS_METERS * 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0.0, 1.0 - a)));
    }

    public static double metersPerDegreeLat() {
        return 111_320.0;
    }

    public static double metersPerDegreeLon(double latitude) {
        return Math.max(1_000.0, 111_320.0 * Math.cos(Math.toRadians(latitude)));
    }

    public static double toNorthMeters(double refLat, double targetLat) {
        return (targetLat - refLat) * metersPerDegreeLat();
    }

    public static double toEastMeters(double refLat, double refLon, double targetLon) {
        return (targetLon - refLon) * metersPerDegreeLon(refLat);
    }

    public static double[] offsetLatLon(double baseLat, double baseLon, double dNorthMeters, double dEastMeters) {
        double newLat = Math.max(-90.0, Math.min(90.0, baseLat + dNorthMeters / metersPerDegreeLat()));
        double newLon = wrapLongitude(baseLon + dEastMeters / metersPerDegreeLon(baseLat));
        return new double[] { newLat, newLon };
    }

    public static ProjectionResult projectOntoSegment(
            double pLat,
            double pLon,
            double aLat,
            double aLon,
            double bLat,
            double bLon
    ) {
        double px = toEastMeters(aLat, aLon, pLon);
        double py = toNorthMeters(aLat, pLat);
        double bx = toEastMeters(aLat, aLon, bLon);
        double by = toNorthMeters(aLat, bLat);

        double lenSq = bx * bx + by * by;
        double t = lenSq < 1e-6 ? 0.0 : Math.max(0.0, Math.min(1.0, (px * bx + py * by) / lenSq));
        double projX = t * bx;
        double projY = t * by;
        double dist = Math.hypot(px - projX, py - projY);
        double[] snapped = offsetLatLon(aLat, aLon, projY, projX);
        return new ProjectionResult(snapped[0], snapped[1], dist);
    }

    private static double wrapLongitude(double lon) {
        if (lon > 180.0) {
            return ((lon + 180.0) % 360.0) - 180.0;
        }
        if (lon < -180.0) {
            return ((lon - 180.0) % 360.0) + 180.0;
        }
        return lon;
    }
}
