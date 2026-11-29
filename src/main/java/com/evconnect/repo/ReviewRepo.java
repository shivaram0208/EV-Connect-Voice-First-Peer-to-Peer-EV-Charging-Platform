package com.evconnect.repo;

import com.evconnect.model.Review;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewRepo extends JpaRepository<Review, Long> {
    List<Review> findByStationIdOrderByIdDesc(Long stationId);
}
