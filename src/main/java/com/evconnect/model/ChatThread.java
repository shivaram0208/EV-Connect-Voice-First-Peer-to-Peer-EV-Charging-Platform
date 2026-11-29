package com.evconnect.model;

import jakarta.persistence.*;
import java.time.*;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"station_id", "driver_id"}))
public class ChatThread {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(name = "station_id") public Long stationId;
    @Column(name = "driver_id") public Long driverId;
    public Long hostId;
    public LocalDateTime updatedAt;
}
