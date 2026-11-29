package com.evconnect.repo;

import com.evconnect.model.Station;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StationRepo extends JpaRepository<Station, Long> {
    List<Station> findByHostIdOrderById(Long hostId);

    /** Row lock so that two people cannot take the last free point at the same moment. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Station s where s.id = :id")
    Optional<Station> lockById(@Param("id") Long id);
}
