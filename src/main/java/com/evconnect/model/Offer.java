package com.evconnect.model;

import jakarta.persistence.*;
import java.time.*;

@Entity

public class Offer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Version public long version;
    public Long threadId;
    public Long stationId;
    public Long driverId;
    public Long byUserId;
    public double pricePerKwh;
    public String status = "PENDING";
    public LocalDateTime decidedAt;
}
