package com.codequest.dto;

import java.util.List;

public record AssessmentSubmissionResponse(
        Long assessmentId,
        int scorePercent,
        boolean passed,
        int xpAwarded,
        int totalXp,
        int currentLevel,
        List<QuestionResultDto> results
) {
    public record QuestionResultDto(
            Long questionId,
            boolean correct,
            String explanation
    ) {}
}
