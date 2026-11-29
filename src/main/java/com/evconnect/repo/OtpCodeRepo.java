package com.evconnect.repo;

import com.evconnect.model.OtpCode;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OtpCodeRepo extends JpaRepository<OtpCode, Long> {
    Optional<OtpCode> findFirstByTargetOrderByIdDesc(String target);
    void deleteByTarget(String target);
}
