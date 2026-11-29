package com.evconnect.service;

import com.evconnect.model.*;
import com.evconnect.model.Booking.Status;
import com.evconnect.repo.*;
import com.evconnect.util.ChargeCalculator;
import com.evconnect.web.ApiException;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class BookingService {
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH);
    private static final Set<String> METHODS = Set.of("UPI", "DEBIT_CARD", "CREDIT_CARD", "WALLET");

    private final SecureRandom random = new SecureRandom();
    private final BookingRepo bookings;
    private final StationRepo stations;
    private final UserRepo users;
    private final PaymentRepo payments;
    private final OfferRepo offers;
    private final ReviewRepo reviews;
    private final NotificationService notify;
    private final boolean demoMode;

    public BookingService(BookingRepo bookings, StationRepo stations, UserRepo users, PaymentRepo payments,
                          OfferRepo offers, ReviewRepo reviews, NotificationService notify,
                          @Value("${app.demo-mode:false}") boolean demoMode) {
        this.bookings = bookings;
        this.stations = stations;
        this.users = users;
        this.payments = payments;
        this.offers = offers;
        this.reviews = reviews;
        this.notify = notify;
        this.demoMode = demoMode;
    }

    /** The price this driver pays: a negotiated price accepted in the last 48 hours, else the listed price. */
    public double priceFor(Station s, Long driverId) {
        LocalDateTime since = LocalDateTime.now().minusHours(48);
        return offers.findByStationIdAndDriverIdAndStatus(s.id, driverId, "ACCEPTED").stream()
                .filter(o -> o.decidedAt != null && o.decidedAt.isAfter(since))
                .max(Comparator.comparing(o -> o.decidedAt))
                .map(o -> Math.min(o.pricePerKwh, s.pricePerKwh))
                .orElse(s.pricePerKwh);
    }

    public Map<String, Object> quote(Long driverId, Long stationId, int minutes) {
        checkDuration(minutes);
        Station s = stations.findById(stationId).orElseThrow(() -> ApiException.notFound("Station"));
        User u = users.findById(driverId).orElseThrow(() -> ApiException.notFound("User"));
        double price = priceFor(s, driverId);
        ChargeCalculator.Estimate e = ChargeCalculator.forDuration(minutes, s.powerKw, u.vehicleMaxKw, u.batteryKwh, price);
        return Map.of("pricePerKwh", price, "listPrice", s.pricePerKwh, "energyKwh", e.energyKwh(),
                "amount", e.cost(), "minutes", minutes);
    }

    public Booking create(Long driverId, Long stationId, LocalDateTime start, int minutes, String note) {
        Station s = stations.lockById(stationId).orElseThrow(() -> ApiException.notFound("Station"));
        if (driverId.equals(s.hostId)) throw ApiException.bad("You cannot book your own station");
        Booking b = new Booking();
        b.stationId = s.id;
        b.driverId = driverId;
        b.hostId = s.hostId;
        b.note = limit(note, 500);
        b.createdAt = LocalDateTime.now();
        schedule(b, s, start, minutes);
        b.code = newCode();
        b.qrSecret = UUID.randomUUID().toString().replace("-", "");
        bookings.save(b);
        announce(b, s, "New booking");
        return b;
    }

    public Booking modify(Long driverId, Long id, LocalDateTime start, int minutes) {
        Booking b = owned(driverId, id);
        requireStatus(b, Status.REQUESTED, Status.APPROVED, Status.CONFIRMED);
        Station s = stations.lockById(b.stationId).orElseThrow(() -> ApiException.notFound("Station"));
        schedule(b, s, start, minutes);
        refund(b);
        announce(b, s, "Booking changed");
        return b;
    }

    private void schedule(Booking b, Station s, LocalDateTime start, int minutes) {
        checkDuration(minutes);
        LocalDateTime now = LocalDateTime.now();
        if (start == null || start.isBefore(now.minusMinutes(5))) throw ApiException.bad("Choose a time in the future");
        if (start.isAfter(now.plusDays(30))) throw ApiException.bad("Bookings open up to 30 days ahead");
        LocalDateTime end = start.plusMinutes(minutes);
        if (!s.online) throw ApiException.conflict("This station is not accepting bookings right now");
        if (!StationService.isOpen(s, start, end)) throw ApiException.conflict("The station is closed for part of that time");
        List<Booking> overlap = bookings.findByStationIdAndEndTimeAfter(s.id, start).stream()
                .filter(o -> !o.id.equals(b.id))
                .filter(o -> StationService.HOLDING.contains(o.status) && o.startTime.isBefore(end))
                .toList();
        // Peak simultaneous use inside the requested period.
        List<LocalDateTime> instants = new ArrayList<>(List.of(start));
        overlap.stream().map(o -> o.startTime).filter(t -> t.isAfter(start)).forEach(instants::add);
        for (LocalDateTime t : instants) {
            long used = overlap.stream().filter(o -> !o.startTime.isAfter(t) && o.endTime.isAfter(t)).count();
            if (used >= s.points) throw ApiException.conflict("That slot is full. Pick another time");
        }
        User u = users.findById(b.driverId).orElseThrow(() -> ApiException.notFound("User"));
        b.pricePerKwh = priceFor(s, b.driverId);
        ChargeCalculator.Estimate e = ChargeCalculator.forDuration(minutes, s.powerKw, u.vehicleMaxKw, u.batteryKwh, b.pricePerKwh);
        b.startTime = start;
        b.endTime = end;
        b.energyKwh = e.energyKwh();
        b.amount = e.cost();
        b.status = s.instantBook ? Status.APPROVED : Status.REQUESTED;
    }

    private void announce(Booking b, Station s, String title) {
        String when = WHEN.format(b.startTime);
        notify.send(b.hostId, "BOOKING", title + " " + b.code + " at " + s.name + ", " + when);
        notify.send(b.driverId, "BOOKING", b.status == Status.APPROVED
                ? "Slot held: " + b.code + ", " + when + ". Pay to confirm."
                : "Request " + b.code + " sent to the host for " + when);
    }

    public Booking decide(Long hostId, Long id, boolean approve) {
        Booking b = hosted(hostId, id);
        requireStatus(b, Status.REQUESTED);
        b.status = approve ? Status.APPROVED : Status.REJECTED;
        notify.send(b.driverId, "BOOKING", approve ? "Host approved " + b.code + ". Pay to confirm."
                : "Host declined " + b.code);
        return b;
    }

    public Booking cancel(Long userId, Long id) {
        Booking b = visible(userId, id);
        requireStatus(b, Status.REQUESTED, Status.APPROVED, Status.CONFIRMED);
        b.status = Status.CANCELLED;
        refund(b);
        notify.send(b.driverId, "CANCEL", "Booking " + b.code + " was cancelled");
        notify.send(b.hostId, "CANCEL", "Booking " + b.code + " was cancelled");
        return b;
    }

    /** Simulated payment. No money moves and no card or bank details are collected. */
    public Payment pay(Long driverId, Long id, String method, String upiId) {
        Booking b = owned(driverId, id);
        stations.lockById(b.stationId);
        requireStatus(b, Status.APPROVED);
        if (method == null || !METHODS.contains(method)) throw ApiException.bad("Choose a payment method");
        if (b.endTime.isBefore(LocalDateTime.now())) throw ApiException.conflict("This slot has already passed");
        if ("UPI".equals(method)) {
            if (upiId == null || !upiId.trim().matches("[\\w.-]{2,}@[A-Za-z]{2,}")) throw ApiException.bad("Enter a UPI ID like name@bank");
            if (upiId.trim().toLowerCase(Locale.ROOT).startsWith("fail@")) throw ApiException.bad("Simulated payment failure. Try another UPI ID");
        }
        Payment p = new Payment();
        p.bookingId = b.id;
        p.driverId = b.driverId;
        p.hostId = b.hostId;
        p.amount = b.amount;
        p.payMethod = method;
        p.status = "SUCCESS";
        p.createdAt = LocalDateTime.now();
        p.receiptNo = "RCPT-" + randomText(10);
        payments.save(p);
        b.status = Status.CONFIRMED;
        notify.send(b.driverId, "PAYMENT", "Payment of ₹" + p.amount + " received. Booking " + b.code + " confirmed.");
        notify.send(b.hostId, "PAYMENT", "₹" + p.amount + " received for booking " + b.code);
        return p;
    }

    private void refund(Booking b) {
        payments.findFirstByBookingIdAndStatus(b.id, "SUCCESS").ifPresent(p -> {
            p.status = "REFUNDED";
            p.refundedAt = LocalDateTime.now();
            notify.send(p.driverId, "PAYMENT", "Simulated refund of ₹" + p.amount + " for " + b.code);
        });
    }

    /** Host verifies a driver on arrival using the QR text or the booking ID. */
    public Booking checkIn(Long hostId, String scanned) {
        String text = scanned == null ? "" : scanned.trim();
        String[] parts = text.split("\\|");
        boolean qr = parts.length == 3 && parts[0].equals("EVC");
        String code = (qr ? parts[1] : text).toUpperCase(Locale.ROOT);
        Booking b = bookings.findByCode(code).orElseThrow(() -> ApiException.notFound("Booking"));
        if (!b.hostId.equals(hostId)) throw ApiException.forbidden();
        if (qr && !b.qrSecret.equals(parts[2])) throw ApiException.bad("QR code does not match this booking");
        requireStatus(b, Status.CONFIRMED);
        LocalDateTime now = LocalDateTime.now();
        // Demo mode allows early check-in so the whole flow can be tried at once.
        if (!demoMode && (now.isBefore(b.startTime.minusMinutes(30)) || now.isAfter(b.endTime))) {
            throw ApiException.conflict("Check-in opens 30 minutes before the slot and closes when it ends");
        }
        b.status = Status.CHECKED_IN;
        notify.send(b.driverId, "BOOKING", "Checked in for " + b.code + ". Happy charging!");
        return b;
    }

    public Booking complete(Long userId, Long id) {
        Booking b = visible(userId, id);
        requireStatus(b, Status.CHECKED_IN);
        b.status = Status.COMPLETED;
        notify.send(b.driverId, "BOOKING", "Charging complete for " + b.code + ". Please rate the host.");
        notify.send(b.hostId, "BOOKING", "Booking " + b.code + " completed");
        return b;
    }

    public void review(Long driverId, Long id, int stars, String text) {
        Booking b = owned(driverId, id);
        requireStatus(b, Status.COMPLETED);
        if (b.reviewed) throw ApiException.conflict("You already reviewed this booking");
        if (stars < 1 || stars > 5) throw ApiException.bad("Give 1 to 5 stars");
        Station s = stations.lockById(b.stationId).orElseThrow(() -> ApiException.notFound("Station"));
        Review r = new Review();
        r.bookingId = b.id;
        r.stationId = s.id;
        r.driverId = driverId;
        r.stars = stars;
        r.body = limit(text, 1000);
        r.createdAt = LocalDateTime.now();
        reviews.save(r);
        s.ratingSum += stars;
        s.ratingCount++;
        b.reviewed = true;
        notify.send(b.hostId, "REVIEW", "New " + stars + "-star review for " + s.name);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(Long userId, boolean asHost) {
        List<Booking> list = asHost ? bookings.findByHostIdOrderByStartTimeDesc(userId)
                : bookings.findByDriverIdOrderByStartTimeDesc(userId);
        return list.stream().map(b -> view(b, userId)).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(Long userId, Long id) {
        return view(visible(userId, id), userId);
    }

    /** The QR code and payment receipt are included only for the people on the booking. */
    public Map<String, Object> view(Booking b, Long viewerId) {
        Station s = stations.findById(b.stationId).orElse(null);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", b.id);
        m.put("code", b.code);
        m.put("stationId", b.stationId);
        m.put("stationName", s == null ? "Station" : s.name);
        m.put("address", s == null ? "" : s.address);
        m.put("lat", s == null ? 0 : s.lat);
        m.put("lng", s == null ? 0 : s.lng);
        m.put("driverName", users.findById(b.driverId).map(u -> u.name).orElse("Driver"));
        m.put("startTime", b.startTime.toString());
        m.put("endTime", b.endTime.toString());
        m.put("energyKwh", b.energyKwh);
        m.put("pricePerKwh", b.pricePerKwh);
        m.put("amount", b.amount);
        m.put("note", b.note);
        m.put("status", b.status.name());
        m.put("reviewed", b.reviewed);
        m.put("isDriver", b.driverId.equals(viewerId));
        if (b.driverId.equals(viewerId) && b.status == Status.CONFIRMED) {
            m.put("qrImage", qrDataUrl("EVC|" + b.code + "|" + b.qrSecret));
            m.put("qrText", "EVC|" + b.code + "|" + b.qrSecret);
        }
        payments.findByDriverIdOrderByIdDesc(b.driverId).stream().filter(p -> p.bookingId.equals(b.id)).findFirst()
                .ifPresent(p -> m.put("receipt", Map.of("receiptNo", p.receiptNo, "amount", p.amount,
                        "method", p.payMethod, "status", p.status, "paidAt", p.createdAt.toString())));
        return m;
    }

    private static String qrDataUrl(String text) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            MatrixToImageWriter.writeToStream(new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 260, 260), "PNG", out);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (WriterException | IOException e) {
            throw new IllegalStateException("Could not create QR code", e);
        }
    }

    private Booking visible(Long userId, Long id) {
        Booking b = bookings.findById(id).orElseThrow(() -> ApiException.notFound("Booking"));
        if (!b.driverId.equals(userId) && !b.hostId.equals(userId)) throw ApiException.forbidden();
        return b;
    }

    private Booking owned(Long driverId, Long id) {
        Booking b = visible(driverId, id);
        if (!b.driverId.equals(driverId)) throw ApiException.forbidden();
        return b;
    }

    private Booking hosted(Long hostId, Long id) {
        Booking b = visible(hostId, id);
        if (!b.hostId.equals(hostId)) throw ApiException.forbidden();
        return b;
    }

    private static void requireStatus(Booking b, Status... allowed) {
        if (!Arrays.asList(allowed).contains(b.status)) {
            throw ApiException.conflict("Not possible while the booking is " + b.status.name().replace('_', ' ').toLowerCase(Locale.ROOT));
        }
    }

    private static void checkDuration(int minutes) {
        if (minutes < 15 || minutes > 720) throw ApiException.bad("Duration must be between 15 minutes and 12 hours");
    }

    private static String limit(String s, int max) {
        return s == null ? null : s.substring(0, Math.min(s.length(), max));
    }

    private String newCode() {
        String code;
        do {
            code = "EVC-" + randomText(6);
        } while (bookings.findByCode(code).isPresent());
        return code;
    }

    private String randomText(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        return sb.toString();
    }
}
