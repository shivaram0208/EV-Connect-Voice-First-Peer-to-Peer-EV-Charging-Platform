package com.evconnect.repo;

import com.evconnect.model.Favorite;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FavoriteRepo extends JpaRepository<Favorite, Long> {
    List<Favorite> findByUserId(Long userId);
    List<Favorite> findByStationId(Long stationId);
    Optional<Favorite> findByUserIdAndStationId(Long userId, Long stationId);
}
