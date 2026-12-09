package com.codequest.repository;

import com.codequest.entity.StudioSource;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StudioSourceRepository extends JpaRepository<StudioSource, Long> {
    List<StudioSource> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);
    List<StudioSource> findTop30ByOrderByCreatedAtDescIdDesc();
}
