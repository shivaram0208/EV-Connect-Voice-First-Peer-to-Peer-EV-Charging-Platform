package com.evconnect.service;

import com.evconnect.geo.GeoUtils;
import com.evconnect.geo.SpatialGrid;
import com.evconnect.geo.StationRanker;
import com.evconnect.model.Booking;
import com.evconnect.model.Station;
import com.evconnect.repo.BookingRepo;
import com.evconnect.repo.StationRepo;
import com.evconnect.web.ApiException;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class StationService {
    /** Booking states that occupy a charging point. */
    public static final EnumSet<Booking.Status> HOLDING = EnumSet.of(Booking.Status.REQUESTED,
            Booking.Status.APPROVED, Booking.Status.CONFIRMED, Booking.Status.CHECKED_IN);

    public record Search(double lat, double lng, double radiusKm, String connector, String kind, Double maxPrice,
                         boolean availableOnly, boolean fastOnly, String sort) {}

    private final StationRepo stations;
    private final BookingRepo bookings;
    private volatile SpatialGrid index;

    public StationService(StationRepo stations, BookingRepo bookings) {
        this.stations = stations;
        this.bookings = bookings;
    }

    public Station get(Long id) {
        return stations.findById(id).orElseThrow(() -> ApiException.notFound("Station"));
    }

    public Station save(Station s) {
        Station saved = stations.save(s);
        index = null;
        return saved;
    }

    private SpatialGrid index() {
        SpatialGrid grid = index;
        if (grid == null) {
            grid = new SpatialGrid();
            for (Station s : stations.findAll()) grid.add(new SpatialGrid.Point(s.id, s.lat, s.lng));
            index = grid;
        }
        return grid;
    }

    public List<Map<String, Object>> search(Search q) {
        if (Math.abs(q.lat()) > 90 || Math.abs(q.lng()) > 180) throw ApiException.bad("Invalid location");
        List<SpatialGrid.Hit> hits = index().within(q.lat(), q.lng(), Math.max(0.1, Math.min(q.radiusKm(), 3000)));
        Map<Long, Station> byId = stations.findAllById(hits.stream().map(SpatialGrid.Hit::id).toList())
                .stream().collect(Collectors.toMap(s -> s.id, Function.identity()));
        LocalDateTime now = LocalDateTime.now();
        Map<Long, List<Booking>> busy = bookings.findByEndTimeAfter(now).stream()
                .collect(Collectors.groupingBy(b -> b.stationId));

        List<Map<String, Object>> out = new ArrayList<>();
        for (SpatialGrid.Hit hit : hits) {
            Station s = byId.get(hit.id());
            if (s == null) continue;
            int free = freeNow(s, busy.getOrDefault(s.id, List.of()), now);
            if (q.connector() != null && !q.connector().isBlank()
                    && !List.of(s.connectors.split(",")).contains(q.connector())) continue;
            if (q.kind() != null && !q.kind().isBlank() && !q.kind().equals(s.kind)) continue;
            if (q.maxPrice() != null && s.pricePerKwh > q.maxPrice()) continue;
            if (q.availableOnly() && free == 0) continue;
            if (q.fastOnly() && s.powerKw < 22) continue;
            Map<String, Object> view = view(s, free);
            view.put("distanceKm", Math.round(hit.distanceKm() * 100) / 100.0);
            view.put("etaMin", GeoUtils.estimateMinutes(hit.distanceKm()));
            view.put("score", StationRanker.score(hit.distanceKm(), s.pricePerKwh, s.rating(), free, s.powerKw));
            out.add(view);
        }
        Comparator<Map<String, Object>> byDistance = Comparator.comparingDouble(m -> (double) m.get("distanceKm"));
        if ("PRICE".equals(q.sort())) {
            Comparator<Map<String, Object>> byPrice = Comparator.comparingDouble(m -> (double) m.get("pricePerKwh"));
            out.sort(byPrice.thenComparing(byDistance));
        } else if ("BEST".equals(q.sort())) {
            Comparator<Map<String, Object>> byScore = Comparator.comparingDouble(m -> (double) m.get("score"));
            out.sort(byScore.reversed().thenComparing(byDistance));
        } else {
            out.sort(byDistance);
        }
        return out.size() > 60 ? new ArrayList<>(out.subList(0, 60)) : out;
    }

    public Map<String, Object> detail(Long id) {
        Station s = get(id);
        LocalDateTime now = LocalDateTime.now();
        return view(s, freeNow(s, bookings.findByStationIdAndEndTimeAfter(id, now), now));
    }

    private int freeNow(Station s, List<Booking> list, LocalDateTime now) {
        if (!s.online || !isOpen(s, now, now.plusMinutes(1))) return 0;
        long used = list.stream().filter(b -> HOLDING.contains(b.status))
                .filter(b -> !b.startTime.isAfter(now) && b.endTime.isAfter(now)).count();
        return (int) Math.max(0, s.points - used);
    }

    /** True when the whole period falls inside the station's open days and hours. */
    public static boolean isOpen(Station s, LocalDateTime from, LocalDateTime to) {
        boolean allDay = s.openFrom.equals(s.openTo);
        boolean overnight = s.openTo.isBefore(s.openFrom);
        // Check every 15 minutes plus the final minute.
        for (LocalDateTime t = from; t.isBefore(to); t = t.plusMinutes(15)) {
            if (!openAt(s, t, allDay, overnight)) return false;
        }
        return openAt(s, to.minusMinutes(1), allDay, overnight);
    }

    private static boolean openAt(Station s, LocalDateTime t, boolean allDay, boolean overnight) {
        LocalTime time = t.toLocalTime();
        boolean early = overnight && time.isBefore(s.openTo);
        // Hours after midnight belong to the previous day's opening.
        String day = (early ? t.minusDays(1) : t).getDayOfWeek().name().substring(0, 3);
        if (!s.openDays.contains(day)) return false;
        if (allDay) return true;
        if (overnight) return early || !time.isBefore(s.openFrom);
        return !time.isBefore(s.openFrom) && time.isBefore(s.openTo);
    }

    public static Map<String, Object> view(Station s, int free) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.id);
        m.put("hostId", s.hostId);
        m.put("name", s.name);
        m.put("address", s.address);
        m.put("city", s.city);
        m.put("lat", s.lat);
        m.put("lng", s.lng);
        m.put("kind", s.kind);
        m.put("premises", s.premises);
        m.put("connectors", List.of(s.connectors.split(",")));
        m.put("powerKw", s.powerKw);
        m.put("pricePerKwh", s.pricePerKwh);
        m.put("points", s.points);
        m.put("freePoints", free);
        m.put("openFrom", s.openFrom.toString());
        m.put("openTo", s.openTo.toString());
        m.put("openDays", s.openDays);
        m.put("amenities", s.amenities);
        m.put("photoUrl", s.photoUrl);
        m.put("online", s.online);
        m.put("instantBook", s.instantBook);
        m.put("autoReply", s.autoReply);
        m.put("verified", s.verified);
        m.put("rating", s.rating());
        m.put("ratingCount", s.ratingCount);
        return m;
    }
}
