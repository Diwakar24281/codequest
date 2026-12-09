package com.codequest.dto;

import java.util.List;
import java.util.Map;

public final class InstructorDtos {

    private InstructorDtos() {}

    public record TimelineStepDto(
            int stepIndex,
            String title,
            String narration,
            String visualType,
            Map<String, Object> visualPayload,
            int durationMs,
            String avatarCue
    ) {}

    public record InstructorTimelineResponse(
            Long lessonId,
            String lessonTitle,
            String audioUrl,
            boolean aiGenerated,
            List<TimelineStepDto> steps
    ) {}
}
