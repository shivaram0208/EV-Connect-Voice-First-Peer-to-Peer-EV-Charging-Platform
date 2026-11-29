package com.evconnect.model;

import jakarta.persistence.*;
import java.time.*;

@Entity

public class Notification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    public Long userId;
    public String category;
    @Column(length = 500) public String message;
    public boolean seen;
    public LocalDateTime createdAt;
}
