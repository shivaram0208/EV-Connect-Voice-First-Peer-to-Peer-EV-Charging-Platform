package com.evconnect.model;

import jakarta.persistence.*;
import java.time.*;

@Entity

public class OtpCode {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false) public String target;
    public String otpHash;
    public Instant createdAt;
    public Instant expiresAt;
    public int attempts;
}
