package com.evconnect.repo;

import com.evconnect.model.Payment;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepo extends JpaRepository<Payment, Long> {
    List<Payment> findByHostIdOrderByIdDesc(Long hostId);
    List<Payment> findByDriverIdOrderByIdDesc(Long driverId);
    Optional<Payment> findFirstByBookingIdAndStatus(Long bookingId, String status);
}
