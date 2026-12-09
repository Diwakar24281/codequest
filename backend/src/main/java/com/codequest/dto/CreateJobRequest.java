package com.codequest.dto;

import com.codequest.entity.JobType;
import jakarta.validation.constraints.NotNull;

public record CreateJobRequest(
        @NotNull(message = "jobType is required")
        JobType jobType,
        String payloadJson
) {}
