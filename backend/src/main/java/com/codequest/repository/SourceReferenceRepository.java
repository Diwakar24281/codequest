package com.codequest.repository;

import com.codequest.entity.SourceReference;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SourceReferenceRepository extends JpaRepository<SourceReference, Long> {
    List<SourceReference> findByMaterialIdOrderByIdAsc(Long materialId);
}
