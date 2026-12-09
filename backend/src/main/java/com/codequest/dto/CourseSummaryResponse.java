package com.codequest.dto;

import com.codequest.entity.Course;
import com.codequest.entity.ProgrammingLanguage;
import com.codequest.entity.SkillTier;

public record CourseSummaryResponse(
        Long id,
        String title,
        String description,
        ProgrammingLanguage language,
        SkillTier difficulty,
        boolean published,
        int sortOrder
) {
    public static CourseSummaryResponse from(Course c) {
        return new CourseSummaryResponse(
                c.getId(), c.getTitle(), c.getDescription(),
                c.getLanguage(), c.getDifficulty(), c.isPublished(), c.getSortOrder()
        );
    }
}
