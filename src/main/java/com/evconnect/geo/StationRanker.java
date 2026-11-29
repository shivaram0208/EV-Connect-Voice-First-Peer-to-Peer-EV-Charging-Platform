package com.evconnect.geo;

/** "Best match" score from 0 to 100: distance 50%, price 20%, rating 15%, free points 10%, power 5%. */
public final class StationRanker {
    private StationRanker() {}

    public static double score(double distanceKm, double pricePerKwh, double rating, int freePoints, double powerKw) {
        double distance = 1 / (1 + distanceKm / 5);
        double price = clamp(1 - pricePerKwh / 40);
        double stars = rating <= 0 ? 0.6 : rating / 5;
        double free = freePoints > 0 ? 1 : 0;
        double power = clamp(powerKw / 60);
        return Math.round((50 * distance + 20 * price + 15 * stars + 10 * free + 5 * power) * 10) / 10.0;
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
