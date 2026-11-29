package com.evconnect.web;

import com.evconnect.service.BookingService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {
    record Create(Long stationId, LocalDateTime startTime, int minutes, String note) {}
    record Change(LocalDateTime startTime, int minutes) {}
    record Pay(String method, String upiId) {}
    record Rating(int stars, String body) {}
    record Scan(String code) {}
    record Decision(boolean approve) {}

    private final BookingService service;

    public BookingController(BookingService service) {
        this.service = service;
    }

    @GetMapping
    public List<Map<String, Object>> list(@RequestAttribute Long userId, @RequestParam(defaultValue = "false") boolean host) {
        return service.list(userId, host);
    }

    @GetMapping("/quote")
    public Map<String, Object> quote(@RequestAttribute Long userId, @RequestParam Long stationId, @RequestParam int minutes) {
        return service.quote(userId, stationId, minutes);
    }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@RequestAttribute Long userId, @PathVariable Long id) {
        return service.detail(userId, id);
    }

    @PostMapping
    public Map<String, Object> create(@RequestAttribute Long userId, @RequestBody Create r) {
        Long id = service.create(userId, r.stationId(), r.startTime(), r.minutes(), r.note()).id;
        return service.detail(userId, id);
    }

    @PutMapping("/{id}")
    public Map<String, Object> modify(@RequestAttribute Long userId, @PathVariable Long id, @RequestBody Change r) {
        service.modify(userId, id, r.startTime(), r.minutes());
        return service.detail(userId, id);
    }

    @PostMapping("/{id}/decision")
    public Map<String, Object> decide(@RequestAttribute Long userId, @PathVariable Long id, @RequestBody Decision r) {
        service.decide(userId, id, r.approve());
        return service.detail(userId, id);
    }

    @PostMapping("/{id}/cancel")
    public Map<String, Object> cancel(@RequestAttribute Long userId, @PathVariable Long id) {
        service.cancel(userId, id);
        return service.detail(userId, id);
    }

    @PostMapping("/{id}/pay")
    public Map<String, Object> pay(@RequestAttribute Long userId, @PathVariable Long id, @RequestBody Pay r) {
        service.pay(userId, id, r.method(), r.upiId());
        return service.detail(userId, id);
    }

    @PostMapping("/check-in")
    public Map<String, Object> checkIn(@RequestAttribute Long userId, @RequestBody Scan r) {
        Long id = service.checkIn(userId, r.code()).id;
        return service.detail(userId, id);
    }

    @PostMapping("/{id}/complete")
    public Map<String, Object> complete(@RequestAttribute Long userId, @PathVariable Long id) {
        service.complete(userId, id);
        return service.detail(userId, id);
    }

    @PostMapping("/{id}/review")
    public Map<String, Object> review(@RequestAttribute Long userId, @PathVariable Long id, @RequestBody Rating r) {
        service.review(userId, id, r.stars(), r.body());
        return service.detail(userId, id);
    }
}
