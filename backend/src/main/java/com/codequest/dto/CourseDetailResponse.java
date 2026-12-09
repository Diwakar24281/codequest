package com.codequest.dto;

import com.codequest.entity.AssessmentType;
import com.codequest.entity.ProgrammingLanguage;
import com.codequest.entity.SkillTier;

import java.util.List;

public record CourseDetailResponse(
        Long id,
        String title,
        String description,
        ProgrammingLanguage language,
        SkillTier difficulty,
        boolean published,
        List<LevelSummaryDto> levels
) {
    public record LevelSummaryDto(
            Long id,
            String title,
            int levelNumber,
            int xpReward,
            List<LessonSummaryDto> lessons,
            List<AssessmentSummaryDto> assessments
    ) {}

    public record LessonSummaryDto(
            Long id,
            String title,
            int durationSeconds,
            int sortOrder
    ) {}

    public record AssessmentSummaryDto(
            Long id,
            String title,
            AssessmentType assessmentType,
            int passingScore,
            int xpReward
    ) {}
}
