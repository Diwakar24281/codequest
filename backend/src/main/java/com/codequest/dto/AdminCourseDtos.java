package com.codequest.dto;

import com.codequest.entity.AssessmentType;
import com.codequest.entity.ProgrammingLanguage;
import com.codequest.entity.QuestionType;
import com.codequest.entity.SkillTier;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AdminCourseDtos() {

    public record CreateCourseRequest(
            @NotBlank String title,
            @NotBlank String description,
            @NotNull ProgrammingLanguage language,
            @NotNull SkillTier difficulty,
            boolean published,
            int sortOrder
    ) {}

    public record CreateLevelRequest(
            @NotBlank String title,
            @Min(1) int levelNumber,
            @Min(10) int xpReward
    ) {}

    public record CreateLessonRequest(
            @NotBlank String title,
            @NotBlank String markdownContent,
            @Min(0) int durationSeconds,
            int sortOrder
    ) {}

    public record CreateAssessmentRequest(
            @NotBlank String title,
            @NotNull AssessmentType assessmentType,
            @Min(1) int passingScore,
            @Min(10) int xpReward
    ) {}

    public record CreateQuestionRequest(
            @NotNull QuestionType questionType,
            @NotBlank String prompt,
            String optionsJson,
            @NotBlank String correctAnswer,
            String explanation
    ) {}
}
