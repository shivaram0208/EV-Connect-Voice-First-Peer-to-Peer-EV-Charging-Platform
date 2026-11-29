package com.evconnect.model;

import jakarta.persistence.*;
import java.time.*;

@Entity

public class Payment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(unique = true) public String receiptNo;
    public Long bookingId;
    public Long driverId;
    public Long hostId;
    public double amount;
    public String payMethod;
    public String status;
    public LocalDateTime createdAt;
    public LocalDateTime refundedAt;
}
