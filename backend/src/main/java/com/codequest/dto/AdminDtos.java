package com.codequest.dto;

import com.codequest.entity.*;
import java.time.Instant;

public final class AdminDtos {

    private AdminDtos() {}

    public record AdminSummaryResponse(
            String status,
            long totalUsers,
            long enabledUsers,
            long totalCourses,
            long publishedCourses,
            long totalSubmissions,
            long totalTutorConversations,
            long totalStudioSources,
            long queuedJobs,
            long processingJobs,
            long failedJobs,
            long completedJobs,
            String sandboxCircuitBreakerState,
            String aiTutorCircuitBreakerState
    ) {}

    public record AdminUserDto(
            Long id,
            String fullName,
            String email,
            Role role,
            boolean enabled,
            int totalXp,
            int currentLevel,
            int currentStreak,
            Instant createdAt
    ) {}

    public record AdminJobDto(
            Long id,
            String userEmail,
            JobType jobType,
            JobStatus status,
            int progressPercent,
            int retryCount,
            int maxRetries,
            String errorMessage,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record AdminSubmissionDto(
            Long id,
            String userEmail,
            ProgrammingLanguage language,
            SubmissionStatus status,
            boolean passed,
            Integer executionMs,
            Instant createdAt
    ) {}

    public record AdminStudioSourceDto(
            Long id,
            String userEmail,
            StudioSourceType sourceType,
            String title,
            Instant createdAt
    ) {}
}
