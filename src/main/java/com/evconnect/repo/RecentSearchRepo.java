package com.evconnect.repo;

import com.evconnect.model.RecentSearch;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecentSearchRepo extends JpaRepository<RecentSearch, Long> {
    List<RecentSearch> findTop8ByUserIdOrderByIdDesc(Long userId);
}
