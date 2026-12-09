package com.codequest.service;

import com.codequest.config.CacheConfig;
import com.codequest.dto.GamificationDtos.BadgeDto;
import com.codequest.dto.GamificationDtos.LeaderboardEntryDto;
import com.codequest.entity.*;
import com.codequest.repository.BadgeRepository;
import com.codequest.repository.UserBadgeRepository;
import com.codequest.repository.UserRepository;
import com.codequest.repository.XpTransactionRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
public class GamificationService {

    private final UserRepository userRepository;
    private final XpTransactionRepository xpTransactionRepository;
    private final BadgeRepository badgeRepository;
    private final UserBadgeRepository userBadgeRepository;

    public GamificationService(
            UserRepository userRepository,
            XpTransactionRepository xpTransactionRepository,
            BadgeRepository badgeRepository,
            UserBadgeRepository userBadgeRepository) {
        this.userRepository = userRepository;
        this.xpTransactionRepository = xpTransactionRepository;
        this.badgeRepository = badgeRepository;
        this.userBadgeRepository = userBadgeRepository;
    }

    @CacheEvict(value = CacheConfig.LEADERBOARD_CACHE, allEntries = true)
    @Transactional
    public void awardXpAndUpdateStreak(User user, int xpAmount, String reason) {
        if (xpAmount > 0) {
            user.setTotalXp(user.getTotalXp() + xpAmount);
            user.setCurrentLevel(1 + (user.getTotalXp() / 250));

            XpTransaction tx = new XpTransaction();
            tx.setUser(user);
            tx.setAmount(xpAmount);
            tx.setReason(reason);
            xpTransactionRepository.save(tx);
        }

        LocalDate today = LocalDate.now();
        LocalDate lastActive = user.getLastActiveDate();
        if (lastActive == null) {
            user.setCurrentStreak(1);
        } else if (lastActive.equals(today.minusDays(1))) {
            user.setCurrentStreak(user.getCurrentStreak() + 1);
        } else if (!lastActive.equals(today)) {
            user.setCurrentStreak(1);
        }
        user.setLastActiveDate(today);
        userRepository.save(user);

        if (user.getCurrentLevel() >= 2) {
            unlockBadgeIfPresent(user, "LEVEL_UP_2");
        }
        if (user.getCurrentStreak() >= 3) {
            unlockBadgeIfPresent(user, "STREAK_3");
        }
    }

    @Transactional
    public void unlockBadgeIfPresent(User user, String badgeCode) {
        badgeRepository.findByCode(badgeCode).ifPresent(badge -> {
            if (!userBadgeRepository.existsByUserIdAndBadgeId(user.getId(), badge.getId())) {
                UserBadge ub = new UserBadge();
                ub.setUser(user);
                ub.setBadge(badge);
                userBadgeRepository.save(ub);
            }
        });
    }

    @Cacheable(value = CacheConfig.LEADERBOARD_CACHE, key = "'top20'")
    @Transactional(readOnly = true)
    public List<LeaderboardEntryDto> getLeaderboard() {
        List<User> top = userRepository.findTop20ByRoleOrderByTotalXpDescIdAsc(Role.STUDENT);
        List<LeaderboardEntryDto> entries = new ArrayList<>();
        for (int i = 0; i < top.size(); i++) {
            User u = top.get(i);
            entries.add(new LeaderboardEntryDto(
                    i + 1,
                    u.getFullName(),
                    u.getPreferredLanguage(),
                    u.getTotalXp(),
                    u.getCurrentLevel(),
                    u.getCurrentStreak()
            ));
        }
        return entries;
    }

    @Transactional(readOnly = true)
    public List<BadgeDto> getUserBadges(Long userId) {
        return userBadgeRepository.findByUserIdOrderByEarnedAtDesc(userId)
                .stream()
                .map(ub -> new BadgeDto(
                        ub.getBadge().getCode(),
                        ub.getBadge().getName(),
                        ub.getBadge().getDescription(),
                        ub.getEarnedAt()))
                .toList();
    }
}
