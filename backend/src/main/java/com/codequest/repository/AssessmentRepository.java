package com.codequest.repository;

import com.codequest.entity.Assessment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AssessmentRepository extends JpaRepository<Assessment, Long> {
    List<Assessment> findByLevelIdOrderByIdAsc(Long levelId);
}
