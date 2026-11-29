package com.evconnect.service;

import com.evconnect.model.Station;
import com.evconnect.model.User;
import com.evconnect.repo.UserRepo;
import java.time.LocalTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/** Loads fictional sample users and stations the first time the app runs in demo mode. */
@Component
public class DataSeeder implements CommandLineRunner {
    private final UserRepo users;
    private final StationService stations;
    private final boolean demoMode;

    public DataSeeder(UserRepo users, StationService stations, @Value("${app.demo-mode:false}") boolean demoMode) {
        this.users = users;
        this.stations = stations;
        this.demoMode = demoMode;
    }

    @Override
    public void run(String... args) {
        if (!demoMode || users.count() > 0) return;
        User driver = user("Arun (Demo Driver)", "9000000001", "driver@demo.in", User.Role.DRIVER);
        driver.vehicleModel = "Sample hatchback EV";
        users.save(driver);
        Long priya = user("Priya (Demo Host)", "9000000002", "host@demo.in", User.Role.BOTH).id;
        Long other = user("Karthik (Sample Host)", "9000000003", "karthik@demo.in", User.Role.HOST).id;
        Long operator = user("Sample Public Operator", "9000000004", "operator@demo.in", User.Role.HOST).id;

        // Priya's two stations need manual approval or manual replies, to show the host side.
        add(priya, "Priya's Home Charger", "Eachanari", "Coimbatore", 10.9245, 76.9790, "PRIVATE", "HOME", "TYPE2,SOCKET_15A", 7.4, 14, 1, false, false);
        add(priya, "Pollachi Road Parking Charge", "Malumichampatti", "Coimbatore", 10.9020, 76.9985, "PRIVATE", "COMMERCIAL", "TYPE2", 11, 15, 2, true, false);

        add(other, "Gandhipuram Apartment Charger", "Cross Cut Road area", "Coimbatore", 11.0190, 76.9660, "PRIVATE", "APARTMENT", "TYPE2", 7.4, 13, 1, true, true);
        add(other, "RS Puram Home Point", "RS Puram", "Coimbatore", 11.0085, 76.9500, "PRIVATE", "HOME", "SOCKET_15A", 3.3, 11, 1, true, true);
        add(other, "Peelamedu Office Charger", "Avinashi Road", "Coimbatore", 11.0268, 77.0090, "PRIVATE", "OFFICE", "CCS2,TYPE2", 22, 18, 2, true, true);
        add(other, "Kinathukadavu Farmhouse Socket", "Kinathukadavu", "Coimbatore", 10.8225, 77.0185, "PRIVATE", "HOME", "SOCKET_15A", 3.3, 10, 1, true, true);
        add(operator, "Ukkadam Public Hub (sample)", "Ukkadam", "Coimbatore", 10.9905, 76.9610, "PUBLIC", "COMMERCIAL", "CCS2,CHADEMO", 60, 22, 4, true, true);
        add(operator, "Saravanampatti Fast Point (sample)", "Sathy Road", "Coimbatore", 11.0797, 76.9997, "PUBLIC", "COMMERCIAL", "CCS2", 50, 21, 2, true, true);
        add(operator, "Singanallur AC Station (sample)", "Trichy Road", "Coimbatore", 10.9996, 77.0320, "PUBLIC", "COMMERCIAL", "TYPE2,BHARAT_AC001", 22, 17, 3, true, true);
        add(operator, "Pollachi Bus Stand Charger (sample)", "Pollachi", "Pollachi", 10.6609, 77.0048, "PUBLIC", "COMMERCIAL", "CCS2,TYPE2", 30, 19, 2, true, true);
        add(operator, "Avinashi Highway Plaza (sample)", "NH544", "Tiruppur", 11.1930, 77.2690, "PUBLIC", "COMMERCIAL", "CCS2", 60, 23, 3, true, true);
        add(other, "Tiruppur Textile Park Charger", "Kumaran Road", "Tiruppur", 11.1075, 77.3398, "PRIVATE", "COMMERCIAL", "TYPE2,GBT", 15, 16, 2, true, true);
        add(operator, "Erode Junction Station (sample)", "Station Road", "Erode", 11.3270, 77.7230, "PUBLIC", "COMMERCIAL", "CCS2,TYPE2", 30, 20, 2, true, true);
        add(other, "Salem Villa Charger", "Fairlands", "Salem", 11.6760, 78.1390, "PRIVATE", "HOME", "TYPE2", 7.4, 13, 1, true, true);
        add(operator, "T Nagar Charge Hub (sample)", "T Nagar", "Chennai", 13.0418, 80.2341, "PUBLIC", "COMMERCIAL", "CCS2,TYPE2", 60, 24, 4, true, true);
        add(other, "Velachery Apartment Point", "Velachery", "Chennai", 12.9790, 80.2200, "PRIVATE", "APARTMENT", "TYPE2", 7.4, 15, 1, true, true);
        add(operator, "Indiranagar Station (sample)", "100 Feet Road", "Bengaluru", 12.9719, 77.6412, "PUBLIC", "COMMERCIAL", "CCS2", 50, 23, 3, true, true);
        add(other, "Whitefield Office Charger", "Whitefield", "Bengaluru", 12.9698, 77.7500, "PRIVATE", "OFFICE", "TYPE2", 11, 17, 2, true, true);
        add(operator, "Hitech City Station (sample)", "Madhapur", "Hyderabad", 17.4483, 78.3915, "PUBLIC", "COMMERCIAL", "CCS2,CHADEMO", 60, 22, 4, true, true);
        add(operator, "Andheri Charge Point (sample)", "Andheri East", "Mumbai", 19.1136, 72.8697, "PUBLIC", "COMMERCIAL", "CCS2,TYPE2", 50, 25, 2, true, true);
        add(operator, "Connaught Place Station (sample)", "Connaught Place", "Delhi", 28.6315, 77.2167, "PUBLIC", "COMMERCIAL", "CCS2,GBT", 60, 21, 4, true, true);
        add(other, "Edappally Home Charger", "Edappally", "Kochi", 10.0261, 76.3086, "PRIVATE", "HOME", "TYPE2", 7.4, 14, 1, true, true);
    }

    private User user(String name, String mobile, String email, User.Role role) {
        User u = new User();
        u.name = name;
        u.mobile = mobile;
        u.email = email;
        u.role = role;
        return users.save(u);
    }

    private void add(Long host, String name, String address, String city, double lat, double lng, String kind,
                     String premises, String connectors, double kw, double price, int points,
                     boolean instant, boolean autoReply) {
        Station s = new Station();
        s.hostId = host;
        s.name = name;
        s.address = address + ", " + city;
        s.city = city;
        s.lat = lat;
        s.lng = lng;
        s.kind = kind;
        s.premises = premises;
        s.connectors = connectors;
        s.powerKw = kw;
        s.pricePerKwh = price;
        s.points = points;
        s.instantBook = instant;
        s.autoReply = autoReply;
        s.verified = kind.equals("PUBLIC");
        s.amenities = kind.equals("PUBLIC") ? "Parking, restroom, refreshments" : "Parking";
        if (premises.equals("OFFICE")) {
            s.openFrom = LocalTime.of(7, 0);
            s.openTo = LocalTime.of(22, 0);
        }
        stations.save(s);
    }
}
