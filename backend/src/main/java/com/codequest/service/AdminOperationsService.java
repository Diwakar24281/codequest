package com.codequest.service;

import com.codequest.dto.AdminDtos.*;
import com.codequest.entity.*;
import com.codequest.exception.ResourceNotFoundException;
import com.codequest.repository.*;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AdminOperationsService {

    private static final Set<String> ALLOWED_CIRCUIT_BREAKERS = Set.of("codeSandbox", "aiTutor");

    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final CodeSubmissionRepository submissionRepository;
    private final TutorConversationRepository conversationRepository;
    private final StudioSourceRepository studioSourceRepository;
    private final AsyncJobRepository asyncJobRepository;
    private final CircuitBreakerRegistry circuitBreakerRegistry;

    public AdminOperationsService(
            UserRepository userRepository,
            CourseRepository courseRepository,
            CodeSubmissionRepository submissionRepository,
            TutorConversationRepository conversationRepository,
            StudioSourceRepository studioSourceRepository,
            AsyncJobRepository asyncJobRepository,
            CircuitBreakerRegistry circuitBreakerRegistry) {
        this.userRepository = userRepository;
        this.courseRepository = courseRepository;
        this.submissionRepository = submissionRepository;
        this.conversationRepository = conversationRepository;
        this.studioSourceRepository = studioSourceRepository;
        this.asyncJobRepository = asyncJobRepository;
        this.circuitBreakerRegistry = circuitBreakerRegistry;
    }

    @Transactional(readOnly = true)
    public AdminSummaryResponse getSummary() {
        List<User> users = userRepository.findAll();
        long enabledUsers = users.stream().filter(User::isEnabled).count();
        List<Course> courses = courseRepository.findAll();
        long publishedCourses = courses.stream().filter(Course::isPublished).count();

        return new AdminSummaryResponse(
                "ADMIN_ACCESS_VERIFIED",
                users.size(),
                enabledUsers,
                courses.size(),
                publishedCourses,
                submissionRepository.count(),
                conversationRepository.count(),
                studioSourceRepository.count(),
                asyncJobRepository.countByStatus(JobStatus.QUEUED),
                asyncJobRepository.countByStatus(JobStatus.PROCESSING),
                asyncJobRepository.countByStatus(JobStatus.FAILED),
                asyncJobRepository.countByStatus(JobStatus.COMPLETED),
                circuitBreakerRegistry.circuitBreaker("codeSandbox").getState().name(),
                circuitBreakerRegistry.circuitBreaker("aiTutor").getState().name()
        );
    }

    @Transactional(readOnly = true)
    public List<AdminUserDto> listUsers() {
        return userRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt", "id"))
                .stream()
                .map(this::toUserDto)
                .toList();
    }

    @Transactional
    public AdminUserDto setUserEnabled(Long userId, boolean enabled, String adminEmail) {
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        if (!enabled && target.getEmail().equalsIgnoreCase(adminEmail)) {
            throw new IllegalArgumentException("You cannot disable your own admin account");
        }
        target.setEnabled(enabled);
        return toUserDto(userRepository.save(target));
    }

    @Transactional
    public AdminUserDto setUserRole(Long userId, Role role, String adminEmail) {
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        if (role != Role.ADMIN && target.getEmail().equalsIgnoreCase(adminEmail)) {
            throw new IllegalArgumentException("You cannot demote your own admin account");
        }
        target.setRole(role);
        return toUserDto(userRepository.save(target));
    }

    @Transactional(readOnly = true)
    public List<AdminJobDto> listJobs(JobStatus status) {
        List<AsyncJob> jobs = status != null
                ? asyncJobRepository.findTop50ByStatusOrderByCreatedAtDescIdDesc(status)
                : asyncJobRepository.findTop50ByOrderByCreatedAtDescIdDesc();
        return jobs.stream().map(this::toJobDto).toList();
    }

    @Transactional
    public AdminJobDto retryJob(Long jobId) {
        AsyncJob job = asyncJobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Async job not found: " + jobId));
        if (job.getStatus() != JobStatus.FAILED) {
            throw new IllegalArgumentException("Only FAILED jobs can be retried");
        }
        if (job.getRetryCount() >= job.getMaxRetries()) {
            throw new IllegalArgumentException("Maximum retry limit reached for job " + jobId);
        }
        job.setRetryCount(job.getRetryCount() + 1);
        job.setStatus(JobStatus.QUEUED);
        job.setProgressPercent(0);
        job.setErrorMessage(null);
        return toJobDto(asyncJobRepository.save(job));
    }

    @Transactional(readOnly = true)
    public List<AdminSubmissionDto> listRecentSubmissions() {
        return submissionRepository.findTop30ByOrderByCreatedAtDescIdDesc()
                .stream()
                .map(s -> new AdminSubmissionDto(
                        s.getId(),
                        s.getUser().getEmail(),
                        s.getLanguage(),
                        s.getStatus(),
                        s.isPassed(),
                        s.getExecutionMs(),
                        s.getCreatedAt()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AdminStudioSourceDto> listRecentStudioSources() {
        return studioSourceRepository.findTop30ByOrderByCreatedAtDescIdDesc()
                .stream()
                .map(s -> new AdminStudioSourceDto(
                        s.getId(),
                        s.getUser().getEmail(),
                        s.getSourceType(),
                        s.getTitle(),
                        s.getCreatedAt()
                ))
                .toList();
    }

    public Map<String, String> resetCircuitBreaker(String name) {
        if (!ALLOWED_CIRCUIT_BREAKERS.contains(name)) {
            throw new IllegalArgumentException("Unknown circuit breaker: " + name);
        }
        var cb = circuitBreakerRegistry.circuitBreaker(name);
        cb.reset();
        return Map.of("name", name, "state", cb.getState().name());
    }

    private AdminUserDto toUserDto(User u) {
        return new AdminUserDto(
                u.getId(),
                u.getFullName(),
                u.getEmail(),
                u.getRole(),
                u.isEnabled(),
                u.getTotalXp(),
                u.getCurrentLevel(),
                u.getCurrentStreak(),
                u.getCreatedAt()
        );
    }

    private AdminJobDto toJobDto(AsyncJob j) {
        return new AdminJobDto(
                j.getId(),
                j.getUser().getEmail(),
                j.getJobType(),
                j.getStatus(),
                j.getProgressPercent(),
                j.getRetryCount(),
                j.getMaxRetries(),
                j.getErrorMessage(),
                j.getCreatedAt(),
                j.getUpdatedAt()
        );
    }
}
