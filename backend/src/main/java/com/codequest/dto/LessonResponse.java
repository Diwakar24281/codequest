package com.codequest.dto;

import com.codequest.entity.Lesson;

public record LessonResponse(
        Long id,
        Long levelId,
        String title,
        String markdownContent,
        String instructorTimelineJson,
        String audioUrl,
        int durationSeconds,
        int sortOrder
) {
    public static LessonResponse from(Lesson l) {
        return new LessonResponse(
                l.getId(),
                l.getLevel().getId(),
                l.getTitle(),
                l.getMarkdownContent(),
                l.getInstructorTimelineJson(),
                l.getAudioUrl(),
                l.getDurationSeconds(),
                l.getSortOrder()
        );
    }
}
