package com.evconnect.repo;

import com.evconnect.model.Offer;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OfferRepo extends JpaRepository<Offer, Long> {
    List<Offer> findByThreadIdAndStatus(Long threadId, String status);
    List<Offer> findByStationIdAndDriverIdAndStatus(Long stationId, Long driverId, String status);
}
