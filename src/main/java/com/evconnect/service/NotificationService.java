package com.evconnect.service;

import com.evconnect.model.Notification;
import com.evconnect.repo.NotificationRepo;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;

@Service
public class NotificationService {
    private final NotificationRepo repo;

    public NotificationService(NotificationRepo repo) {
        this.repo = repo;
    }

    public void send(Long userId, String category, String message) {
        if (userId == null) return;
        Notification n = new Notification();
        n.userId = userId;
        n.category = category;
        n.message = message;
        n.createdAt = LocalDateTime.now();
        repo.save(n);
    }
}
