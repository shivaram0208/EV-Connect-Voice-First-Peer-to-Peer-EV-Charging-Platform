package com.evconnect.web;

import com.evconnect.model.*;
import com.evconnect.repo.*;
import com.evconnect.service.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/host")
public class HostController {
    record StationForm(String name, String address, String city, Double lat, Double lng, String premises,
                       List<String> connectors, Double powerKw, Double pricePerKwh, Integer points, String openFrom,
                       String openTo, List<String> openDays, String amenities, Boolean instantBook, Boolean autoReply) {}

    private static final Set<String> CONNECTORS = Set.of("CCS2", "TYPE2", "CHADEMO", "GBT", "BHARAT_AC001", "SOCKET_15A");
    private static final Set<String> DAYS = Set.of("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN");

    private final StationRepo stations;
    private final StationService stationService;
    private final UserRepo users;
    private final BookingRepo bookings;
    private final PaymentRepo payments;
    private final FavoriteRepo favorites;
    private final FileStorage files;
    private final NotificationService notify;

    public HostController(StationRepo stations, StationService stationService, UserRepo users, BookingRepo bookings,
                          PaymentRepo payments, FavoriteRepo favorites, FileStorage files, NotificationService notify) {
        this.stations = stations;
        this.stationService = stationService;
        this.users = users;
        this.bookings = bookings;
        this.payments = payments;
        this.favorites = favorites;
        this.files = files;
        this.notify = notify;
    }

    @GetMapping("/stations")
    public List<Map<String, Object>> mine(@RequestAttribute Long userId) {
        requireHost(userId);
        return stations.findByHostIdOrderById(userId).stream().map(s -> stationService.detail(s.id)).toList();
    }

    @PostMapping("/stations")
    public Map<String, Object> create(@RequestAttribute Long userId, @RequestBody StationForm f) {
        requireHost(userId);
        Station s = new Station();
        s.hostId = userId;
        apply(s, f);
        return stationService.detail(stationService.save(s).id);
    }

    @PutMapping("/stations/{id}")
    public Map<String, Object> update(@RequestAttribute Long userId, @PathVariable Long id, @RequestBody StationForm f) {
        Station s = own(userId, id);
        apply(s, f);
        stationService.save(s);
        return stationService.detail(id);
    }

    @PostMapping("/stations/{id}/photo")
    public Map<String, Object> photo(@RequestAttribute Long userId, @PathVariable Long id,
                                     @RequestParam("file") MultipartFile file) {
        Station s = own(userId, id);
        s.photoUrl = files.saveImage(file);
        stationService.save(s);
        return stationService.detail(id);
    }

    @PostMapping("/stations/{id}/toggle")
    public Map<String, Object> toggle(@RequestAttribute Long userId, @PathVariable Long id) {
        Station s = own(userId, id);
        s.online = !s.online;
        stationService.save(s);
        if (s.online) {
            favorites.findByStationId(id).forEach(f -> notify.send(f.userId, "AVAILABILITY", s.name + " is accepting bookings again"));
        }
        return stationService.detail(id);
    }

    @GetMapping("/earnings")
    public Map<String, Object> earnings(@RequestAttribute Long userId) {
        requireHost(userId);
        List<Payment> list = payments.findByHostIdOrderByIdDesc(userId);
        List<Payment> paid = list.stream().filter(p -> p.status.equals("SUCCESS")).toList();
        Map<LocalDate, Double> byDay = new LinkedHashMap<>();
        for (int i = 6; i >= 0; i--) byDay.put(LocalDate.now().minusDays(i), 0.0);
        paid.forEach(p -> byDay.computeIfPresent(p.createdAt.toLocalDate(), (d, v) -> v + p.amount));
        List<Booking> all = bookings.findByHostIdOrderByStartTimeDesc(userId);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("revenue", Math.round(paid.stream().mapToDouble(p -> p.amount).sum() * 100) / 100.0);
        m.put("completed", all.stream().filter(b -> b.status == Booking.Status.COMPLETED).count());
        m.put("pending", all.stream().filter(b -> b.status == Booking.Status.REQUESTED).count());
        m.put("stationCount", stations.findByHostIdOrderById(userId).size());
        m.put("daily", byDay.entrySet().stream().map(e -> Map.of("date", e.getKey().toString(), "amount", e.getValue())).toList());
        m.put("transactions", list.stream().limit(30).map(p -> Map.of("receiptNo", p.receiptNo, "amount", p.amount,
                "method", p.payMethod, "status", p.status, "at", p.createdAt.toString())).toList());
        return m;
    }

    private void apply(Station s, StationForm f) {
        if (blank(f.name()) || blank(f.address())) throw ApiException.bad("Name and address are required");
        if (f.lat() == null || f.lng() == null || f.lat() < 6 || f.lat() > 38 || f.lng() < 68 || f.lng() > 98) {
            throw ApiException.bad("Pick a location inside India");
        }
        if (f.connectors() == null || f.connectors().isEmpty() || !CONNECTORS.containsAll(f.connectors())) {
            throw ApiException.bad("Select at least one connector type");
        }
        if (f.openDays() == null || f.openDays().isEmpty() || !DAYS.containsAll(f.openDays())) {
            throw ApiException.bad("Select at least one open day");
        }
        if (f.pricePerKwh() == null || !(f.pricePerKwh() >= 1 && f.pricePerKwh() <= 100)) throw ApiException.bad("Price must be ₹1 to ₹100 per kWh");
        if (f.powerKw() == null || !(f.powerKw() >= 1 && f.powerKw() <= 360)) throw ApiException.bad("Power must be 1 to 360 kW");
        if (f.points() == null || f.points() < 1 || f.points() > 20) throw ApiException.bad("Charging points must be 1 to 20");
        try {
            s.openFrom = LocalTime.parse(f.openFrom());
            s.openTo = LocalTime.parse(f.openTo());
        } catch (RuntimeException e) {
            throw ApiException.bad("Enter opening and closing times");
        }
        s.name = f.name().trim();
        s.address = f.address().trim();
        s.city = f.city();
        s.lat = f.lat();
        s.lng = f.lng();
        s.premises = f.premises() == null ? "HOME" : f.premises();
        s.connectors = String.join(",", f.connectors());
        s.powerKw = f.powerKw();
        s.pricePerKwh = f.pricePerKwh();
        s.points = f.points();
        s.openDays = String.join(",", f.openDays());
        s.amenities = f.amenities();
        s.instantBook = Boolean.TRUE.equals(f.instantBook());
        s.autoReply = Boolean.TRUE.equals(f.autoReply());
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private Station own(Long userId, Long id) {
        Station s = stationService.get(id);
        if (!userId.equals(s.hostId)) throw ApiException.forbidden();
        return s;
    }

    private void requireHost(Long userId) {
        if (!users.findById(userId).map(User::canHost).orElse(false)) {
            throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "Change your account type to provider in Profile");
        }
    }
}
