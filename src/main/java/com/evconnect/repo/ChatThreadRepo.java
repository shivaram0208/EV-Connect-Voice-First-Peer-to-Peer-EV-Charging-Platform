package com.evconnect.repo;

import com.evconnect.model.ChatThread;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatThreadRepo extends JpaRepository<ChatThread, Long> {
    Optional<ChatThread> findByStationIdAndDriverId(Long stationId, Long driverId);
    List<ChatThread> findByDriverIdOrHostIdOrderByUpdatedAtDesc(Long driverId, Long hostId);
}
