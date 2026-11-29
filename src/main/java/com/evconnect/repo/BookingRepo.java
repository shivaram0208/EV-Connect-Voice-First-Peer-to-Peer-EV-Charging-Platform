package com.evconnect.repo;

import com.evconnect.model.Booking;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRepo extends JpaRepository<Booking, Long> {
    List<Booking> findByDriverIdOrderByStartTimeDesc(Long driverId);
    List<Booking> findByHostIdOrderByStartTimeDesc(Long hostId);
    List<Booking> findByStationIdAndEndTimeAfter(Long stationId, java.time.LocalDateTime after);
    List<Booking> findByEndTimeAfter(java.time.LocalDateTime after);
    Optional<Booking> findByCode(String code);
}
