package com.evconnect.model;

import jakarta.persistence.*;
import java.time.*;

@Entity

public class RecentSearch {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    public Long userId;
    @Column(length = 500) public String query;
    public LocalDateTime createdAt;
}
