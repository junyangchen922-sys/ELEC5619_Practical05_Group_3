package com.elec5619.tripplanner.service;

/**
 * Great-circle distance between two points on the earth.
 *
 * Extracted from DraftGroundingService when UC-R1 needed the same calculation
 * to measure the gap between consecutive activities. Both callers compare a
 * distance against a threshold rather than reporting it to three decimal
 * places, so the spherical approximation is enough; the error against the
 * ellipsoid is well under a percent at the ranges either of them uses.
 */
public final class Distances {

    private static final double EARTH_RADIUS_KM = 6371.0;

    private Distances() {
    }

    public static double kilometresBetween(double fromLatitude, double fromLongitude,
                                           double toLatitude, double toLongitude) {
        double lat1 = Math.toRadians(fromLatitude);
        double lat2 = Math.toRadians(toLatitude);
        double deltaLat = lat2 - lat1;
        double deltaLon = Math.toRadians(toLongitude - fromLongitude);

        double a = Math.sin(deltaLat / 2) * Math.sin(deltaLat / 2)
                + Math.cos(lat1) * Math.cos(lat2)
                * Math.sin(deltaLon / 2) * Math.sin(deltaLon / 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }
}
