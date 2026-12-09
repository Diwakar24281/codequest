package com.codequest.service;

import com.codequest.dto.AsyncJobResponse;
import com.codequest.dto.CreateJobRequest;
import com.codequest.entity.AsyncJob;
import com.codequest.entity.JobStatus;
import com.codequest.entity.Role;
import com.codequest.entity.User;
import com.codequest.exception.ResourceNotFoundException;
import com.codequest.repository.AsyncJobRepository;
import com.codequest.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AsyncJobService {

    private final AsyncJobRepository asyncJobRepository;
    private final UserRepository userRepository;

    public AsyncJobService(AsyncJobRepository asyncJobRepository, UserRepository userRepository) {
        this.asyncJobRepository = asyncJobRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public AsyncJobResponse enqueue(String userEmail, CreateJobRequest request) {
        User user = userRepository.findByEmailIgnoreCase(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        AsyncJob job = new AsyncJob();
        job.setUser(user);
        job.setJobType(request.jobType());
        job.setStatus(JobStatus.QUEUED);
        job.setProgressPercent(0);
        job.setPayloadJson(request.payloadJson());

        return AsyncJobResponse.from(asyncJobRepository.save(job));
    }

    @Transactional(readOnly = true)
    public List<AsyncJobResponse> listUserJobs(String userEmail) {
        User user = userRepository.findByEmailIgnoreCase(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return asyncJobRepository.findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(AsyncJobResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public AsyncJobResponse getJob(Long jobId, String userEmail) {
        AsyncJob job = findAndVerifyAccess(jobId, userEmail);
        return AsyncJobResponse.from(job);
    }

    @Transactional
    public AsyncJobResponse retryJob(Long jobId, String userEmail) {
        AsyncJob job = findAndVerifyAccess(jobId, userEmail);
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
        return AsyncJobResponse.from(asyncJobRepository.save(job));
    }

    private AsyncJob findAndVerifyAccess(Long jobId, String userEmail) {
        User caller = userRepository.findByEmailIgnoreCase(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        AsyncJob job = asyncJobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Async job not found: " + jobId));
        if (caller.getRole() != Role.ADMIN && !job.getUser().getId().equals(caller.getId())) {
            throw new AccessDeniedException("You do not have access to this job");
        }
        return job;
    }
}
