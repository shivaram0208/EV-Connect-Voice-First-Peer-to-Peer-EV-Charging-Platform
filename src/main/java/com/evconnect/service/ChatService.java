package com.evconnect.service;

import com.evconnect.model.*;
import com.evconnect.repo.*;
import com.evconnect.util.Privacy;
import com.evconnect.web.ApiException;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ChatService {
    private final ChatThreadRepo threads;
    private final ChatMessageRepo messages;
    private final OfferRepo offers;
    private final StationRepo stations;
    private final UserRepo users;
    private final NotificationService notify;

    public ChatService(ChatThreadRepo threads, ChatMessageRepo messages, OfferRepo offers,
                       StationRepo stations, UserRepo users, NotificationService notify) {
        this.threads = threads;
        this.messages = messages;
        this.offers = offers;
        this.stations = stations;
        this.users = users;
        this.notify = notify;
    }

    public ChatThread open(Long driverId, Long stationId) {
        Station s = stations.findById(stationId).orElseThrow(() -> ApiException.notFound("Station"));
        if (driverId.equals(s.hostId)) throw ApiException.bad("This is your own station");
        return threads.findByStationIdAndDriverId(stationId, driverId).orElseGet(() -> {
            ChatThread t = new ChatThread();
            t.stationId = stationId;
            t.driverId = driverId;
            t.hostId = s.hostId;
            t.updatedAt = LocalDateTime.now();
            return threads.save(t);
        });
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(Long userId) {
        return threads.findByDriverIdOrHostIdOrderByUpdatedAtDesc(userId, userId).stream().map(t -> {
            Map<String, Object> m = header(t, userId);
            m.put("last", messages.findFirstByThreadIdOrderByIdDesc(t.id).map(x -> x.body).orElse("No messages yet"));
            return m;
        }).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> conversation(Long userId, Long threadId) {
        ChatThread t = member(userId, threadId);
        Map<String, Object> m = header(t, userId);
        m.put("messages", messages.findByThreadIdOrderById(threadId).stream().map(x -> {
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("id", x.id);
            v.put("mine", userId.equals(x.senderId));
            v.put("kind", x.kind);
            v.put("body", x.body);
            v.put("imageUrl", x.imageUrl);
            v.put("lat", x.lat);
            v.put("lng", x.lng);
            v.put("at", x.createdAt.toString());
            if (x.offerId != null) {
                offers.findById(x.offerId).ifPresent(o -> v.put("offer", Map.of("id", o.id, "price", o.pricePerKwh,
                        "status", o.status, "canRespond", o.status.equals("PENDING") && !o.byUserId.equals(userId))));
            }
            return v;
        }).toList());
        return m;
    }

    public void sendText(Long userId, Long threadId, String body) {
        ChatThread t = member(userId, threadId);
        if (body == null || body.isBlank() || body.length() > 900) throw ApiException.bad("Write a message of up to 900 characters");
        post(t, userId, "TEXT", Privacy.mask(body.trim()), null, null, null, null);
    }

    public void sendImage(Long userId, Long threadId, String url) {
        post(member(userId, threadId), userId, "IMAGE", "Photo", url, null, null, null);
    }

    public void sendLocation(Long userId, Long threadId, Double lat, Double lng) {
        ChatThread t = member(userId, threadId);
        if (lat == null || lng == null || Math.abs(lat) > 90 || Math.abs(lng) > 180) throw ApiException.bad("Invalid location");
        post(t, userId, "LOCATION", "Shared a location", null, lat, lng, null);
    }

    /** The driver proposes a price; the host can then accept, reject or counter. */
    public void offer(Long userId, Long threadId, double price) {
        ChatThread t = member(userId, threadId);
        if (!userId.equals(t.driverId)) throw ApiException.bad("Only the driver can start an offer");
        Station s = stations.findById(t.stationId).orElseThrow(() -> ApiException.notFound("Station"));
        checkPrice(price, s);
        offers.findByThreadIdAndStatus(threadId, "PENDING").forEach(o -> o.status = "WITHDRAWN");
        Offer o = newOffer(t, userId, price);
        post(t, userId, "OFFER", "Offer: ₹" + price + " per kWh", null, null, null, o.id);
        if (s.autoReply) autoReply(t, s, o);
    }

    public void respond(Long userId, Long offerId, String action, Double counterPrice) {
        Offer o = offers.findById(offerId).orElseThrow(() -> ApiException.notFound("Offer"));
        ChatThread t = member(userId, o.threadId);
        if (o.byUserId.equals(userId)) throw ApiException.bad("Wait for the other person to respond");
        if (!"PENDING".equals(o.status)) throw ApiException.conflict("This offer is already closed");
        Station s = stations.findById(t.stationId).orElseThrow(() -> ApiException.notFound("Station"));
        switch (action == null ? "" : action) {
            case "ACCEPT" -> decide(t, o, userId, "ACCEPTED", "Accepted ₹" + o.pricePerKwh + " per kWh. Valid for bookings made in the next 48 hours.");
            case "REJECT" -> decide(t, o, userId, "REJECTED", "Sorry, I cannot accept that price.");
            case "COUNTER" -> {
                if (counterPrice == null) throw ApiException.bad("Enter your counter price");
                checkPrice(counterPrice, s);
                o.status = "COUNTERED";
                Offer c = newOffer(t, userId, counterPrice);
                post(t, userId, "OFFER", "Counter offer: ₹" + counterPrice + " per kWh", null, null, null, c.id);
                if (s.autoReply && userId.equals(t.driverId)) autoReply(t, s, c);
            }
            default -> throw ApiException.bad("Unknown action");
        }
    }

    /** Simulated host: accepts from 90% of list price, counters from 70%, otherwise declines. */
    private void autoReply(ChatThread t, Station s, Offer o) {
        double ratio = o.pricePerKwh / s.pricePerKwh;
        if (ratio >= 0.9) {
            decide(t, o, t.hostId, "ACCEPTED", "Auto-reply: Accepted ₹" + o.pricePerKwh + " per kWh. Book within 48 hours to use it.");
        } else if (ratio >= 0.7) {
            double counter = Math.round((o.pricePerKwh + s.pricePerKwh * 0.95) / 2 * 2) / 2.0;
            o.status = "COUNTERED";
            Offer c = newOffer(t, t.hostId, counter);
            post(t, t.hostId, "OFFER", "Auto-reply counter: ₹" + counter + " per kWh", null, null, null, c.id);
        } else {
            decide(t, o, t.hostId, "REJECTED", "Auto-reply: That is too low for this charger.");
        }
    }

    private void decide(ChatThread t, Offer o, Long by, String status, String text) {
        o.status = status;
        o.decidedAt = LocalDateTime.now();
        post(t, by, "TEXT", text, null, null, null, null);
    }

    private Offer newOffer(ChatThread t, Long by, double price) {
        Offer o = new Offer();
        o.threadId = t.id;
        o.stationId = t.stationId;
        o.driverId = t.driverId;
        o.byUserId = by;
        o.pricePerKwh = price;
        return offers.save(o);
    }

    private static void checkPrice(double price, Station s) {
        if (!(price >= 1 && price <= s.pricePerKwh)) throw ApiException.bad("Offer between ₹1 and the listed ₹" + s.pricePerKwh);
    }

    private void post(ChatThread t, Long sender, String kind, String body, String image, Double lat, Double lng, Long offerId) {
        ChatMessage m = new ChatMessage();
        m.threadId = t.id;
        m.senderId = sender;
        m.kind = kind;
        m.body = body;
        m.imageUrl = image;
        m.lat = lat;
        m.lng = lng;
        m.offerId = offerId;
        m.createdAt = LocalDateTime.now();
        messages.save(m);
        t.updatedAt = m.createdAt;
        Long other = sender.equals(t.driverId) ? t.hostId : t.driverId;
        String from = users.findById(sender).map(u -> u.name).orElse("Someone");
        notify.send(other, kind.equals("OFFER") ? "OFFER" : "MESSAGE", from + ": " + body);
    }

    private Map<String, Object> header(ChatThread t, Long userId) {
        Map<String, Object> m = new LinkedHashMap<>();
        Long other = userId.equals(t.driverId) ? t.hostId : t.driverId;
        m.put("id", t.id);
        m.put("stationId", t.stationId);
        m.put("stationName", stations.findById(t.stationId).map(s -> s.name).orElse("Station"));
        m.put("listPrice", stations.findById(t.stationId).map(s -> s.pricePerKwh).orElse(0.0));
        m.put("with", users.findById(other).map(u -> u.name).orElse("User"));
        m.put("isDriver", userId.equals(t.driverId));
        return m;
    }

    private ChatThread member(Long userId, Long threadId) {
        ChatThread t = threads.findById(threadId).orElseThrow(() -> ApiException.notFound("Chat"));
        if (!userId.equals(t.driverId) && !userId.equals(t.hostId)) throw ApiException.forbidden();
        return t;
    }
}
