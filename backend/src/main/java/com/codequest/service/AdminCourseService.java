package com.codequest.service;

import com.codequest.config.CacheConfig;
import com.codequest.dto.AdminCourseDtos.*;
import com.codequest.dto.CourseDetailResponse;
import com.codequest.dto.CourseSummaryResponse;
import com.codequest.dto.LessonResponse;
import com.codequest.entity.*;
import com.codequest.exception.ResourceNotFoundException;
import com.codequest.repository.*;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class AdminCourseService {

    private final CourseRepository courseRepository;
    private final LevelRepository levelRepository;
    private final LessonRepository lessonRepository;
    private final AssessmentRepository assessmentRepository;
    private final QuestionRepository questionRepository;

    public AdminCourseService(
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

    @Transactional(readOnly = true)
    public List<CourseSummaryResponse> listAllCoursesForAdmin() {
        return courseRepository.findAllByOrderBySortOrderAscIdAsc()
                .stream()
                .map(CourseSummaryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public CourseDetailResponse getCourseDetailForAdmin(Long courseId) {
        Course course = courseRepository.findById(courseId)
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

    @Caching(evict = {
            @CacheEvict(value = CacheConfig.COURSES_CACHE, allEntries = true),
            @CacheEvict(value = CacheConfig.COURSE_DETAIL_CACHE, key = "#courseId")
    })
    @Transactional
    public CourseSummaryResponse updateCourse(Long courseId, CreateCourseRequest req) {
        Course c = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + courseId));
        c.setTitle(req.title().trim());
        c.setDescription(req.description().trim());
        c.setLanguage(req.language());
        c.setDifficulty(req.difficulty());
        c.setPublished(req.published());
        c.setSortOrder(req.sortOrder());
        return CourseSummaryResponse.from(courseRepository.save(c));
    }

    @Caching(evict = {
            @CacheEvict(value = CacheConfig.COURSES_CACHE, allEntries = true),
            @CacheEvict(value = CacheConfig.COURSE_DETAIL_CACHE, allEntries = true)
    })
    @Transactional
    public CourseSummaryResponse createCourse(CreateCourseRequest req) {
        Course c = new Course();
        c.setTitle(req.title().trim());
        c.setDescription(req.description().trim());
        c.setLanguage(req.language());
        c.setDifficulty(req.difficulty());
        c.setPublished(req.published());
        c.setSortOrder(req.sortOrder());
        return CourseSummaryResponse.from(courseRepository.save(c));
    }

    @Caching(evict = {
            @CacheEvict(value = CacheConfig.COURSES_CACHE, allEntries = true),
            @CacheEvict(value = CacheConfig.COURSE_DETAIL_CACHE, key = "#courseId")
    })
    @Transactional
    public CourseSummaryResponse setCoursePublished(Long courseId, boolean published) {
        Course c = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + courseId));
        c.setPublished(published);
        return CourseSummaryResponse.from(courseRepository.save(c));
    }

    @CacheEvict(value = CacheConfig.COURSE_DETAIL_CACHE, key = "#courseId")
    @Transactional
    public Level createLevel(Long courseId, CreateLevelRequest req) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + courseId));
        Level level = new Level();
        level.setCourse(course);
        level.setTitle(req.title().trim());
        level.setLevelNumber(req.levelNumber());
        level.setXpReward(req.xpReward());
        return levelRepository.save(level);
    }

    @Caching(evict = {
            @CacheEvict(value = CacheConfig.COURSE_DETAIL_CACHE, allEntries = true),
            @CacheEvict(value = CacheConfig.LESSONS_CACHE, allEntries = true)
    })
    @Transactional
    public LessonResponse createLesson(Long levelId, CreateLessonRequest req) {
        Level level = levelRepository.findById(levelId)
                .orElseThrow(() -> new ResourceNotFoundException("Level not found: " + levelId));
        Lesson lesson = new Lesson();
        lesson.setLevel(level);
        lesson.setTitle(req.title().trim());
        lesson.setMarkdownContent(req.markdownContent());
        lesson.setDurationSeconds(req.durationSeconds());
        lesson.setSortOrder(req.sortOrder());
        return LessonResponse.from(lessonRepository.save(lesson));
    }

    @Caching(evict = {
            @CacheEvict(value = CacheConfig.COURSE_DETAIL_CACHE, allEntries = true),
            @CacheEvict(value = CacheConfig.ASSESSMENTS_CACHE, allEntries = true)
    })
    @Transactional
    public Long createAssessment(Long levelId, CreateAssessmentRequest req) {
        Level level = levelRepository.findById(levelId)
                .orElseThrow(() -> new ResourceNotFoundException("Level not found: " + levelId));
        Assessment a = new Assessment();
        a.setLevel(level);
        a.setTitle(req.title().trim());
        a.setAssessmentType(req.assessmentType());
        a.setPassingScore(req.passingScore());
        a.setXpReward(req.xpReward());
        return assessmentRepository.save(a).getId();
    }

    @CacheEvict(value = CacheConfig.ASSESSMENTS_CACHE, key = "#assessmentId")
    @Transactional
    public Long addQuestion(Long assessmentId, CreateQuestionRequest req) {
        Assessment a = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment not found: " + assessmentId));
        Question q = new Question();
        q.setAssessment(a);
        q.setQuestionType(req.questionType());
        q.setPrompt(req.prompt());
        q.setOptionsJson(req.optionsJson());
        q.setCorrectAnswer(req.correctAnswer());
        q.setExplanation(req.explanation());
        return questionRepository.save(q).getId();
    }

    @CacheEvict(value = CacheConfig.COURSE_DETAIL_CACHE, allEntries = true)
    @Transactional
    public Map<String, Object> updateLevel(Long levelId, CreateLevelRequest req) {
        Level level = levelRepository.findById(levelId)
                .orElseThrow(() -> new ResourceNotFoundException("Level not found: " + levelId));
        level.setTitle(req.title().trim());
        level.setLevelNumber(req.levelNumber());
        level.setXpReward(req.xpReward());
        Level saved = levelRepository.save(level);
        return Map.of("id", saved.getId(), "title", saved.getTitle(), "levelNumber", saved.getLevelNumber(), "xpReward", saved.getXpReward());
    }

    @Caching(evict = {
            @CacheEvict(value = CacheConfig.COURSE_DETAIL_CACHE, allEntries = true),
            @CacheEvict(value = CacheConfig.LESSONS_CACHE, key = "#lessonId")
    })
    @Transactional
    public LessonResponse updateLesson(Long lessonId, CreateLessonRequest req) {
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson not found: " + lessonId));
        lesson.setTitle(req.title().trim());
        lesson.setMarkdownContent(req.markdownContent());
        lesson.setDurationSeconds(req.durationSeconds());
        lesson.setSortOrder(req.sortOrder());
        return LessonResponse.from(lessonRepository.save(lesson));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listQuestionsForAdmin(Long assessmentId) {
        if (!assessmentRepository.existsById(assessmentId)) {
            throw new ResourceNotFoundException("Assessment not found: " + assessmentId);
        }
        return questionRepository.findByAssessmentIdOrderByIdAsc(assessmentId)
                .stream()
                .map(q -> Map.<String, Object>of(
                        "id", q.getId(),
                        "questionType", q.getQuestionType().name(),
                        "prompt", q.getPrompt(),
                        "optionsJson", q.getOptionsJson() != null ? q.getOptionsJson() : "[]",
                        "correctAnswer", q.getCorrectAnswer() != null ? q.getCorrectAnswer() : "",
                        "explanation", q.getExplanation() != null ? q.getExplanation() : ""
                ))
                .toList();
    }

    @CacheEvict(value = CacheConfig.ASSESSMENTS_CACHE, allEntries = true)
    @Transactional
    public Map<String, Object> updateQuestion(Long questionId, CreateQuestionRequest req) {
        Question q = questionRepository.findById(questionId)
                .orElseThrow(() -> new ResourceNotFoundException("Question not found: " + questionId));
        q.setQuestionType(req.questionType());
        q.setPrompt(req.prompt());
        q.setOptionsJson(req.optionsJson());
        q.setCorrectAnswer(req.correctAnswer());
        q.setExplanation(req.explanation());
        Question saved = questionRepository.save(q);
        return Map.of("id", saved.getId(), "prompt", saved.getPrompt());
    }
}
