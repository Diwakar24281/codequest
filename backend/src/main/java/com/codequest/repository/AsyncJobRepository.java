package com.codequest.repository;

import com.codequest.entity.AsyncJob;
import com.codequest.entity.JobStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AsyncJobRepository extends JpaRepository<AsyncJob, Long> {
    List<AsyncJob> findByUserIdOrderByCreatedAtDesc(Long userId);
    List<AsyncJob> findByStatusOrderByCreatedAtAsc(JobStatus status);
    List<AsyncJob> findTop50ByOrderByCreatedAtDescIdDesc();
    List<AsyncJob> findTop50ByStatusOrderByCreatedAtDescIdDesc(JobStatus status);
    long countByStatus(JobStatus status);
}
