package com.evconnect.model;

import jakarta.persistence.*;
import java.time.*;

@Entity

public class Booking {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Version public long version;
    @Column(unique = true) public String code;
    public String qrSecret;
    public Long stationId;
    public Long driverId;
    public Long hostId;
    public LocalDateTime startTime;
    public LocalDateTime endTime;
    public double energyKwh;
    public double pricePerKwh;
    public double amount;
    @Column(length = 500) public String note;
    @Enumerated(EnumType.STRING) public Status status;
    public LocalDateTime createdAt;
    public boolean reviewed;

    public enum Status { REQUESTED, APPROVED, CONFIRMED, CHECKED_IN, COMPLETED, CANCELLED, REJECTED }
}
