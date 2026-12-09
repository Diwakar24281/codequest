package com.codequest.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.Map;

public record AssessmentSubmissionRequest(
        @NotEmpty(message = "Answers map cannot be empty")
        Map<Long, String> answers
) {}
