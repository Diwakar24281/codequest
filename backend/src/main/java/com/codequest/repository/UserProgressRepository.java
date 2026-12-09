package com.codequest.repository;

import com.codequest.entity.ProgressStatus;
import com.codequest.entity.UserProgress;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserProgressRepository extends JpaRepository<UserProgress, Long> {
    Optional<UserProgress> findByUserIdAndLessonId(Long userId, Long lessonId);
    Optional<UserProgress> findByUserIdAndAssessmentId(Long userId, Long assessmentId);
    List<UserProgress> findByUserId(Long userId);
    long countByUserIdAndLessonIsNotNullAndStatus(Long userId, ProgressStatus status);
    long countByUserIdAndAssessmentIsNotNullAndStatus(Long userId, ProgressStatus status);
}
