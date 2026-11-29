package com.evconnect.web;

import com.evconnect.model.*;
import com.evconnect.repo.*;
import com.evconnect.service.NotificationService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class MiscController {
    record Ticket(String category, String details, Long stationId) {}

    private final NotificationRepo notifications;
    private final SupportTicketRepo tickets;
    private final NotificationService notify;

    public MiscController(NotificationRepo notifications, SupportTicketRepo tickets, NotificationService notify) {
        this.notifications = notifications;
        this.tickets = tickets;
        this.notify = notify;
    }

    @GetMapping("/notifications")
    public List<Notification> list(@RequestAttribute Long userId) {
        return notifications.findTop30ByUserIdOrderByIdDesc(userId);
    }

    @PostMapping("/notifications/read")
    @Transactional
    public void markRead(@RequestAttribute Long userId) {
        notifications.findByUserIdAndSeenFalse(userId).forEach(n -> n.seen = true);
    }

    @GetMapping("/support")
    public List<SupportTicket> myTickets(@RequestAttribute Long userId) {
        return tickets.findByUserIdOrderByIdDesc(userId);
    }

    @PostMapping("/support")
    public SupportTicket raise(@RequestAttribute Long userId, @RequestBody Ticket r) {
        if (r.category() == null || !Set.of("SUPPORT", "PROBLEM", "EMERGENCY").contains(r.category())
                || r.details() == null || r.details().isBlank() || r.details().length() > 1900) {
            throw ApiException.bad("Describe the issue");
        }
        SupportTicket t = new SupportTicket();
        t.userId = userId;
        t.category = r.category();
        t.details = r.details().trim();
        t.stationId = r.stationId();
        t.createdAt = LocalDateTime.now();
        tickets.save(t);
        notify.send(userId, "SUPPORT", "Ticket #" + t.id + " recorded (demo: no support team is connected)");
        return t;
    }
}
