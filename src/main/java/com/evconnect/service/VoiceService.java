package com.evconnect.service;

import com.evconnect.model.Booking;
import com.evconnect.model.RecentSearch;
import com.evconnect.repo.RecentSearchRepo;
import com.evconnect.voice.VoiceCommand;
import com.evconnect.voice.VoiceIntentParser;
import com.evconnect.voice.VoiceReplies;
import com.evconnect.web.ApiException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.stereotype.Service;

/** Turns a transcript into an answer plus an action for the app. Bookings need a spoken or tapped "yes". */
@Service
public class VoiceService {

    public record Pending(Long stationId, String startTime, int minutes) {}

    public record Request(String text, String lang, Double lat, Double lng, List<Long> resultIds, Pending pending) {}

    private final VoiceIntentParser parser = new VoiceIntentParser();
    private final StationService stations;
    private final BookingService bookings;
    private final RecentSearchRepo recent;

    public VoiceService(StationService stations, BookingService bookings, RecentSearchRepo recent) {
        this.stations = stations;
        this.bookings = bookings;
        this.recent = recent;
    }

    public Map<String, Object> handle(Long userId, Request r) {
        if (r.text() == null || r.text().isBlank() || r.text().length() > 400) throw ApiException.bad("Say or type a short command");
        if (r.lat() == null || r.lng() == null) throw ApiException.bad("Location is needed");
        String lang = r.lang() == null ? "en" : r.lang().split("-")[0];
        VoiceCommand c = parser.parse(r.text());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("transcript", r.text());
        out.put("intent", c.intent.name());
        out.put("action", "NONE");

        switch (c.intent) {
            case SEARCH -> search(userId, r, c, lang, out);
            case BOOK -> proposeBooking(userId, r, c, lang, out);
            case CONFIRM -> {
                if (r.pending() == null) {
                    out.put("reply", VoiceReplies.say(lang, "pick"));
                } else {
                    Booking b = bookings.create(userId, r.pending().stationId(),
                            LocalDateTime.parse(r.pending().startTime()), r.pending().minutes(), "Booked by voice");
                    out.put("action", "OPEN_BOOKING");
                    out.put("bookingId", b.id);
                    out.put("reply", VoiceReplies.say(lang, "booked", b.code));
                }
            }
            case DENY -> {
                out.put("action", "CLEAR_PENDING");
                out.put("reply", VoiceReplies.say(lang, "denied"));
            }
            case NAVIGATE -> {
                Long id = pick(r, c);
                if (id == null) {
                    out.put("reply", VoiceReplies.say(lang, "pick"));
                } else {
                    out.put("action", "NAVIGATE");
                    out.put("stationId", id);
                    out.put("reply", String.valueOf(stations.get(id).name));
                }
            }
            case MY_BOOKINGS, CANCEL_BOOKING -> {
                // Cancelling is finished on screen, so a misheard word never cancels anything.
                out.put("action", "SHOW_BOOKINGS");
                out.put("reply", "");
            }
            case EMERGENCY -> {
                out.put("action", "EMERGENCY");
                out.put("reply", VoiceReplies.say(lang, "emergency"));
            }
            default -> out.put("reply", VoiceReplies.say(lang, "help"));
        }
        return out;
    }

    private void search(Long userId, Request r, VoiceCommand c, String lang, Map<String, Object> out) {
        double lat = c.placeLat != null ? c.placeLat : r.lat();
        double lng = c.placeLng != null ? c.placeLng : r.lng();
        double radius = c.radiusKm != null ? c.radiusKm : 25;
        StationService.Search q = new StationService.Search(lat, lng, radius, c.connector, c.kind, c.maxPrice,
                c.availableOnly || c.nearestOne, c.fastOnly, c.sort == null ? "DISTANCE" : c.sort);
        List<Map<String, Object>> found = stations.search(q);
        RecentSearch s = new RecentSearch();
        s.userId = userId;
        s.query = r.text();
        s.createdAt = LocalDateTime.now();
        recent.save(s);

        out.put("action", "SHOW_RESULTS");
        out.put("stations", found);
        out.put("center", Map.of("lat", lat, "lng", lng));
        out.put("radiusKm", radius);
        if (found.isEmpty()) {
            out.put("reply", VoiceReplies.say(lang, "none", number(radius)));
            return;
        }
        Map<String, Object> top = found.get(0);
        int free = (int) top.get("freePoints");
        String availability = free > 0 ? VoiceReplies.say(lang, "free", free) : VoiceReplies.say(lang, "busy");
        out.put("reply", VoiceReplies.say(lang, "found", found.size(), top.get("name"),
                number((double) top.get("distanceKm")), top.get("etaMin"), number((double) top.get("pricePerKwh")), availability));
    }

    private void proposeBooking(Long userId, Request r, VoiceCommand c, String lang, Map<String, Object> out) {
        Long id = pick(r, c);
        if (id == null) {
            out.put("reply", VoiceReplies.say(lang, "pick"));
            return;
        }
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
        LocalDateTime start;
        if (c.hour != null) {
            start = now.toLocalDate().atTime(c.hour, c.minute);
            if (c.tomorrow) start = start.plusDays(1);
            else if (start.isBefore(now)) start = start.plusDays(1);
        } else {
            // Next quarter hour, at least 10 minutes away.
            start = now.plusMinutes(10);
            start = start.plusMinutes((15 - start.getMinute() % 15) % 15);
            if (c.tomorrow) start = start.plusDays(1);
        }
        int minutes = c.durationMin == null ? 60 : c.durationMin;
        Map<String, Object> quote = bookings.quote(userId, id, minutes);
        String name = stations.get(id).name;
        out.put("action", "CONFIRM_BOOKING");
        out.put("pending", new Pending(id, start.toString(), minutes));
        out.put("stationName", name);
        out.put("quote", quote);
        out.put("reply", VoiceReplies.say(lang, "confirm", name,
                start.format(DateTimeFormatter.ofPattern("d/M")), start.format(DateTimeFormatter.ofPattern("HH:mm")),
                minutes, number((double) quote.get("amount"))));
    }

    private static Long pick(Request r, VoiceCommand c) {
        if (r.resultIds() == null || r.resultIds().isEmpty()) return null;
        int n = c.ordinal == null ? 1 : c.ordinal;
        return n >= 1 && n <= r.resultIds().size() ? r.resultIds().get(n - 1) : null;
    }

    private static String number(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.1f", v);
    }
}
