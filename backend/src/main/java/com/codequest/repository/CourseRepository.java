package com.codequest.repository;

import com.codequest.entity.Course;
import com.codequest.entity.ProgrammingLanguage;
import com.codequest.entity.SkillTier;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CourseRepository extends JpaRepository<Course, Long> {
    List<Course> findByPublishedTrueOrderBySortOrderAscIdAsc();
    List<Course> findByPublishedTrueAndLanguageOrderBySortOrderAscIdAsc(ProgrammingLanguage language);
    List<Course> findByPublishedTrueAndLanguageAndDifficultyOrderBySortOrderAscIdAsc(
            ProgrammingLanguage language, SkillTier difficulty);
    List<Course> findAllByOrderBySortOrderAscIdAsc();
}
