package com.evconnect.model;

import jakarta.persistence.*;
import java.time.*;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = "booking_id"))
public class Review {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(name = "booking_id") public Long bookingId;
    public Long stationId;
    public Long driverId;
    public int stars;
    @Column(length = 1000) public String body;
    public LocalDateTime createdAt;
}
