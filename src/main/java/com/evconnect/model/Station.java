package com.evconnect.model;

import jakarta.persistence.*;
import java.time.*;

@Entity

public class Station {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    public Long hostId;
    @Column(nullable = false) public String name;
    @Column(length = 500) public String address;
    public String city;
    public double lat;
    public double lng;
    public String kind = "PRIVATE";
    public String premises = "HOME";
    public String connectors = "TYPE2";
    public double powerKw = 7.4;
    public double pricePerKwh = 15;
    public int points = 1;
    public LocalTime openFrom = LocalTime.MIDNIGHT;
    public LocalTime openTo = LocalTime.MIDNIGHT;
    public String openDays = "MON,TUE,WED,THU,FRI,SAT,SUN";
    @Column(length = 500) public String amenities;
    public String photoUrl;
    public boolean online = true;
    public boolean instantBook = true;
    public boolean autoReply = true;
    public boolean verified;
    public double ratingSum;
    public int ratingCount;

    public double rating() { return ratingCount == 0 ? 0 : Math.round(ratingSum / ratingCount * 10) / 10.0; }
}
