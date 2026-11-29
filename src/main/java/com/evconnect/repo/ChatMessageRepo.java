package com.evconnect.repo;

import com.evconnect.model.ChatMessage;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatMessageRepo extends JpaRepository<ChatMessage, Long> {
    List<ChatMessage> findByThreadIdOrderById(Long threadId);
    Optional<ChatMessage> findFirstByThreadIdOrderByIdDesc(Long threadId);
}
