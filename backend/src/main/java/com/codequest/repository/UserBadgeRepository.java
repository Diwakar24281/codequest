package com.codequest.repository;

import com.codequest.entity.UserBadge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserBadgeRepository extends JpaRepository<UserBadge, Long> {
    boolean existsByUserIdAndBadgeId(Long userId, Long badgeId);
    List<UserBadge> findByUserIdOrderByEarnedAtDesc(Long userId);
}
