package com.evconnect.model;

import jakarta.persistence.*;
import java.time.*;

@Entity

public class ChatMessage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    public Long threadId;
    public Long senderId;
    public String kind;
    @Column(length = 1000) public String body;
    public String imageUrl;
    public Double lat;
    public Double lng;
    public Long offerId;
    public LocalDateTime createdAt;
}
