package com.codequest.service;

import com.codequest.config.CacheConfig;
import com.codequest.dto.AssessmentDetailResponse;
import com.codequest.dto.CourseDetailResponse;
import com.codequest.dto.CourseSummaryResponse;
import com.codequest.dto.LessonResponse;
import com.codequest.entity.*;
import com.codequest.exception.ResourceNotFoundException;
import com.codequest.repository.*;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CourseService {

    private final CourseRepository courseRepository;
    private final LevelRepository levelRepository;
    private final LessonRepository lessonRepository;
    private final AssessmentRepository assessmentRepository;
    private final QuestionRepository questionRepository;

    public CourseService(
            CourseRepository courseRepository,
            LevelRepository levelRepository,
            LessonRepository lessonRepository,
            AssessmentRepository assessmentRepository,
            QuestionRepository questionRepository) {
        this.courseRepository = courseRepository;
        this.levelRepository = levelRepository;
        this.lessonRepository = lessonRepository;
        this.assessmentRepository = assessmentRepository;
        this.questionRepository = questionRepository;
    }

    @Cacheable(value = CacheConfig.COURSES_CACHE, key = "(#language != null ? #language.name() : 'ALL') + '_' + (#difficulty != null ? #difficulty.name() : 'ALL')")
    @Transactional(readOnly = true)
    public List<CourseSummaryResponse> listPublishedCourses(ProgrammingLanguage language, SkillTier difficulty) {
        List<Course> courses;
        if (language != null && difficulty != null) {
            courses = courseRepository.findByPublishedTrueAndLanguageAndDifficultyOrderBySortOrderAscIdAsc(language, difficulty);
        } else if (language != null) {
            courses = courseRepository.findByPublishedTrueAndLanguageOrderBySortOrderAscIdAsc(language);
        } else {
            courses = courseRepository.findByPublishedTrueOrderBySortOrderAscIdAsc();
        }
        return courses.stream().map(CourseSummaryResponse::from).toList();
    }

    @Cacheable(value = CacheConfig.COURSE_DETAIL_CACHE, key = "#courseId")
    @Transactional(readOnly = true)
    public CourseDetailResponse getPublishedCourseDetail(Long courseId) {
        Course course = courseRepository.findById(courseId)
                .filter(Course::isPublished)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + courseId));

        List<CourseDetailResponse.LevelSummaryDto> levelDtos = levelRepository
                .findByCourseIdOrderByLevelNumberAsc(course.getId())
                .stream()
                .map(level -> {
                    List<CourseDetailResponse.LessonSummaryDto> lessons = lessonRepository
                            .findByLevelIdOrderBySortOrderAscIdAsc(level.getId())
                            .stream()
                            .map(l -> new CourseDetailResponse.LessonSummaryDto(
                                    l.getId(), l.getTitle(), l.getDurationSeconds(), l.getSortOrder()))
                            .toList();
                    List<CourseDetailResponse.AssessmentSummaryDto> assessments = assessmentRepository
                            .findByLevelIdOrderByIdAsc(level.getId())
                            .stream()
                            .map(a -> new CourseDetailResponse.AssessmentSummaryDto(
                                    a.getId(), a.getTitle(), a.getAssessmentType(), a.getPassingScore(), a.getXpReward()))
                            .toList();
                    return new CourseDetailResponse.LevelSummaryDto(
                            level.getId(), level.getTitle(), level.getLevelNumber(), level.getXpReward(), lessons, assessments);
                })
                .toList();

        return new CourseDetailResponse(
                course.getId(),
                course.getTitle(),
                course.getDescription(),
                course.getLanguage(),
                course.getDifficulty(),
                course.isPublished(),
                levelDtos
        );
    }

    @Cacheable(value = CacheConfig.LESSONS_CACHE, key = "#lessonId")
    @Transactional(readOnly = true)
    public LessonResponse getLesson(Long lessonId) {
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson not found: " + lessonId));
        return LessonResponse.from(lesson);
    }

    @Cacheable(value = CacheConfig.ASSESSMENTS_CACHE, key = "#assessmentId")
    @Transactional(readOnly = true)
    public AssessmentDetailResponse getAssessmentForStudent(Long assessmentId) {
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment not found: " + assessmentId));
        List<AssessmentDetailResponse.QuestionPublicDto> questions = questionRepository
                .findByAssessmentIdOrderByIdAsc(assessment.getId())
                .stream()
                .map(q -> new AssessmentDetailResponse.QuestionPublicDto(
                        q.getId(), q.getQuestionType(), q.getPrompt(), q.getOptionsJson()))
                .toList();
        return new AssessmentDetailResponse(
                assessment.getId(),
                assessment.getLevel().getId(),
                assessment.getTitle(),
                assessment.getAssessmentType(),
                assessment.getPassingScore(),
                assessment.getXpReward(),
                questions
        );
    }
}
