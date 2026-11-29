package com.evconnect.web;

import com.evconnect.model.Favorite;
import com.evconnect.repo.*;
import com.evconnect.service.StationService;
import com.evconnect.util.ChargeCalculator;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class StationController {
    private final StationService stations;
    private final ReviewRepo reviews;
    private final UserRepo users;
    private final FavoriteRepo favorites;
    private final RecentSearchRepo recent;

    public StationController(StationService stations, ReviewRepo reviews, UserRepo users,
                             FavoriteRepo favorites, RecentSearchRepo recent) {
        this.stations = stations;
        this.reviews = reviews;
        this.users = users;
        this.favorites = favorites;
        this.recent = recent;
    }

    @GetMapping("/stations")
    public List<Map<String, Object>> search(@RequestParam double lat, @RequestParam double lng,
            @RequestParam(defaultValue = "25") double radius,
            @RequestParam(required = false) String connector, @RequestParam(required = false) String kind,
            @RequestParam(required = false) Double maxPrice,
            @RequestParam(defaultValue = "false") boolean available, @RequestParam(defaultValue = "false") boolean fast,
            @RequestParam(defaultValue = "DISTANCE") String sort) {
        return stations.search(new StationService.Search(lat, lng, radius, connector, kind, maxPrice, available, fast, sort));
    }

    @GetMapping("/stations/{id}")
    public Map<String, Object> detail(@RequestAttribute Long userId, @PathVariable Long id) {
        Map<String, Object> m = stations.detail(id);
        m.put("favorite", favorites.findByUserIdAndStationId(userId, id).isPresent());
        m.put("hostName", users.findById((Long) m.get("hostId")).map(u -> u.name).orElse("Operator"));
        m.put("reviews", reviews.findByStationIdOrderByIdDesc(id).stream().map(r -> Map.of(
                "stars", r.stars, "body", r.body == null ? "" : r.body,
                "by", users.findById(r.driverId).map(u -> u.name).orElse("Driver"))).toList());
        return m;
    }

    @PostMapping("/favorites/{stationId}")
    public Map<String, Boolean> toggle(@RequestAttribute Long userId, @PathVariable Long stationId) {
        stations.get(stationId);
        Optional<Favorite> existing = favorites.findByUserIdAndStationId(userId, stationId);
        if (existing.isPresent()) {
            favorites.delete(existing.get());
            return Map.of("favorite", false);
        }
        Favorite f = new Favorite();
        f.userId = userId;
        f.stationId = stationId;
        favorites.save(f);
        return Map.of("favorite", true);
    }

    @GetMapping("/favorites")
    public List<Map<String, Object>> favorites(@RequestAttribute Long userId) {
        return favorites.findByUserId(userId).stream().map(f -> stations.detail(f.stationId)).toList();
    }

    @GetMapping("/recent-searches")
    public List<String> recent(@RequestAttribute Long userId) {
        return recent.findTop8ByUserIdOrderByIdDesc(userId).stream().map(r -> r.query).distinct().toList();
    }

    @GetMapping("/calculator")
    public ChargeCalculator.Estimate calculate(@RequestParam double battery, @RequestParam int from,
            @RequestParam int to, @RequestParam double charger,
            @RequestParam(defaultValue = "0") double vehicleMax, @RequestParam double price) {
        try {
            return ChargeCalculator.toTarget(battery, from, to, charger, vehicleMax, price);
        } catch (IllegalArgumentException e) {
            throw ApiException.bad(e.getMessage());
        }
    }
}
