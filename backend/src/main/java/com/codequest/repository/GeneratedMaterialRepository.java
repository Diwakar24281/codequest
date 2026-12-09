package com.codequest.repository;

import com.codequest.entity.GeneratedMaterial;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GeneratedMaterialRepository extends JpaRepository<GeneratedMaterial, Long> {
    List<GeneratedMaterial> findBySourceIdOrderByCreatedAtDescIdDesc(Long sourceId);
}
