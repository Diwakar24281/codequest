package com.codequest.dto;

import com.codequest.entity.ProgrammingLanguage;
import java.time.Instant;
import java.util.List;

public record GamificationDtos() {

    public record LeaderboardEntryDto(
            int rank,
            String fullName,
            ProgrammingLanguage preferredLanguage,
            int totalXp,
            int currentLevel,
            int currentStreak
    ) {}

    public record BadgeDto(
            String code,
            String name,
            String description,
            Instant earnedAt
    ) {}

    public record ProgressSummaryDto(
            int totalXp,
            int currentLevel,
            int currentStreak,
            long completedLessons,
            long completedAssessments,
            List<BadgeDto> badges
    ) {}

    public record LessonCompleteResponse(
            Long lessonId,
            boolean newlyCompleted,
            int xpAwarded,
            int totalXp,
            int currentLevel,
            int currentStreak
    ) {}
}
