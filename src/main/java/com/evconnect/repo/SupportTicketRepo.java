package com.evconnect.repo;

import com.evconnect.model.SupportTicket;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SupportTicketRepo extends JpaRepository<SupportTicket, Long> {
    List<SupportTicket> findByUserIdOrderByIdDesc(Long userId);
}
