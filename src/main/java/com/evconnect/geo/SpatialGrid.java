package com.evconnect.geo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * In-memory spatial index. The map is split into square cells (default 0.1 degree, about 11 km),
 * so a radius query only measures points in cells that can fall inside the circle.
 * Intended for India; it does not wrap around the 180th meridian.
 */
public class SpatialGrid {

    public record Point(long id, double lat, double lng) {}

    public record Hit(long id, double distanceKm) {}

    private static final double KM_PER_DEGREE = 111.195;
    private final double cellDeg;
    private final Map<Long, List<Point>> cells = new HashMap<>();
    private int size;

    public SpatialGrid() {
        this(0.1);
    }

    public SpatialGrid(double cellDeg) {
        this.cellDeg = cellDeg;
    }

    public void add(Point p) {
        cells.computeIfAbsent(key(cell(p.lat()), cell(p.lng())), k -> new ArrayList<>()).add(p);
        size++;
    }

    public int size() {
        return size;
    }

    /** All points within radiusKm, nearest first. */
    public List<Hit> within(double lat, double lng, double radiusKm) {
        double latSpan = radiusKm / KM_PER_DEGREE;
        double edgeLat = Math.min(89.0, Math.abs(lat) + latSpan);
        double lngSpan = radiusKm / (KM_PER_DEGREE * Math.cos(Math.toRadians(edgeLat)));
        long rows = (long) (2 * latSpan / cellDeg) + 2;
        long cols = (long) (2 * lngSpan / cellDeg) + 2;
        List<Hit> hits = new ArrayList<>();
        if (rows * cols > cells.size()) {
            // Search area covers more cells than are occupied: cheaper to visit the occupied ones.
            cells.values().forEach(list -> collect(list, lat, lng, radiusKm, hits));
        } else {
            for (int r = cell(lat - latSpan); r <= cell(lat + latSpan); r++) {
                for (int c = cell(lng - lngSpan); c <= cell(lng + lngSpan); c++) {
                    List<Point> list = cells.get(key(r, c));
                    if (list != null) collect(list, lat, lng, radiusKm, hits);
                }
            }
        }
        hits.sort(Comparator.comparingDouble(Hit::distanceKm).thenComparingLong(Hit::id));
        return hits;
    }

    /** The k nearest points: the search radius doubles until enough points are inside it. */
    public List<Hit> nearest(double lat, double lng, int k) {
        double radius = 5;
        while (true) {
            List<Hit> hits = within(lat, lng, radius);
            if (hits.size() >= Math.min(k, size) || radius > 21000) {
                return new ArrayList<>(hits.subList(0, Math.min(k, hits.size())));
            }
            radius *= 2;
        }
    }

    private void collect(List<Point> list, double lat, double lng, double radiusKm, List<Hit> out) {
        for (Point p : list) {
            double d = GeoUtils.haversineKm(lat, lng, p.lat(), p.lng());
            if (d <= radiusKm) out.add(new Hit(p.id(), d));
        }
    }

    private int cell(double degrees) {
        return (int) Math.floor(degrees / cellDeg);
    }

    private static long key(int row, int col) {
        return ((long) row << 32) ^ (col & 0xffffffffL);
    }
}
