package com.evconnect.model;

import jakarta.persistence.*;
import java.time.*;

@Entity

public class SupportTicket {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    public Long userId;
    public String category;
    @Column(length = 2000) public String details;
    public Long stationId;
    public String status = "OPEN";
    public LocalDateTime createdAt;
}
