package com.codequest.repository;

import com.codequest.entity.CodeSubmission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CodeSubmissionRepository extends JpaRepository<CodeSubmission, Long> {
    List<CodeSubmission> findTop20ByUserIdOrderByCreatedAtDescIdDesc(Long userId);
    List<CodeSubmission> findTop30ByOrderByCreatedAtDescIdDesc();
    Optional<CodeSubmission> findByIdAndUserId(Long id, Long userId);
}
