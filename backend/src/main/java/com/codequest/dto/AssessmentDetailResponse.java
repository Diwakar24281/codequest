package com.codequest.dto;

import com.codequest.entity.AssessmentType;
import com.codequest.entity.QuestionType;

import java.util.List;

public record AssessmentDetailResponse(
        Long id,
        Long levelId,
        String title,
        AssessmentType assessmentType,
        int passingScore,
        int xpReward,
        List<QuestionPublicDto> questions
) {
    public record QuestionPublicDto(
            Long id,
            QuestionType questionType,
            String prompt,
            String optionsJson
    ) {}
}
