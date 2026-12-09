package com.codequest.dto;

import com.codequest.entity.AsyncJob;
import com.codequest.entity.JobStatus;
import com.codequest.entity.JobType;

import java.time.Instant;

public record AsyncJobResponse(
        Long id,
        Long userId,
        JobType jobType,
        JobStatus status,
        int progressPercent,
        int retryCount,
        int maxRetries,
        String errorMessage,
        Instant createdAt,
        Instant updatedAt,
        Instant startedAt,
        Instant completedAt
) {
    public static AsyncJobResponse from(AsyncJob job) {
        return new AsyncJobResponse(
                job.getId(),
                job.getUser().getId(),
                job.getJobType(),
                job.getStatus(),
                job.getProgressPercent(),
                job.getRetryCount(),
                job.getMaxRetries(),
                job.getErrorMessage(),
                job.getCreatedAt(),
                job.getUpdatedAt(),
                job.getStartedAt(),
                job.getCompletedAt()
        );
    }
}
