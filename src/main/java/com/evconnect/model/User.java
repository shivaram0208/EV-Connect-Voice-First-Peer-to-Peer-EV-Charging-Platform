package com.evconnect.model;

import jakarta.persistence.*;
import java.time.*;

@Entity
@Table(name = "app_user")
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(unique = true, nullable = false) public String mobile;
    @Column(unique = true, nullable = false) public String email;
    @Column(nullable = false) public String name;
    @Enumerated(EnumType.STRING) public Role role = Role.DRIVER;
    public String language = "en";
    public String photoUrl;
    public String vehicleModel;
    public double batteryKwh = 30;
    public double vehicleMaxKw;
    public String vehicleConnector = "CCS2";

    public enum Role { DRIVER, HOST, BOTH }

    public boolean canHost() { return role != Role.DRIVER; }
}
