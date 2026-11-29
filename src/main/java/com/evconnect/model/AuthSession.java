package com.evconnect.model;

import jakarta.persistence.*;
import java.time.*;

@Entity

public class AuthSession {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(unique = true) public String tokenHash;
    public Long userId;
    public Instant expiresAt;
}
