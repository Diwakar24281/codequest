package com.codequest.controller;

import com.codequest.dto.AdminCourseDtos.*;
import com.codequest.dto.CourseDetailResponse;
import com.codequest.dto.CourseSummaryResponse;
import com.codequest.dto.LessonResponse;
import com.codequest.entity.Level;
import com.codequest.service.AdminCourseService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminCourseController {

    private final AdminCourseService adminCourseService;

    public AdminCourseController(AdminCourseService adminCourseService) {
        this.adminCourseService = adminCourseService;
    }

    @GetMapping("/courses")
    public ResponseEntity<List<CourseSummaryResponse>> listAllCourses() {
        return ResponseEntity.ok(adminCourseService.listAllCoursesForAdmin());
    }

    @GetMapping("/courses/{id}")
    public ResponseEntity<CourseDetailResponse> getCourseDetail(@PathVariable Long id) {
        return ResponseEntity.ok(adminCourseService.getCourseDetailForAdmin(id));
    }

    @PostMapping("/courses")
    public ResponseEntity<CourseSummaryResponse> createCourse(@Valid @RequestBody CreateCourseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminCourseService.createCourse(request));
    }

    @PutMapping("/courses/{id}")
    public ResponseEntity<CourseSummaryResponse> updateCourse(
            @PathVariable Long id, @Valid @RequestBody CreateCourseRequest request) {
        return ResponseEntity.ok(adminCourseService.updateCourse(id, request));
    }

    @PatchMapping("/courses/{id}/publish")
    public ResponseEntity<CourseSummaryResponse> publishCourse(
            @PathVariable Long id, @RequestParam boolean published) {
        return ResponseEntity.ok(adminCourseService.setCoursePublished(id, published));
    }

    @PostMapping("/courses/{courseId}/levels")
    public ResponseEntity<Map<String, Object>> createLevel(
            @PathVariable Long courseId, @Valid @RequestBody CreateLevelRequest request) {
        Level level = adminCourseService.createLevel(courseId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("id", level.getId(), "title", level.getTitle(), "levelNumber", level.getLevelNumber()));
    }

    @PostMapping("/levels/{levelId}/lessons")
    public ResponseEntity<LessonResponse> createLesson(
            @PathVariable Long levelId, @Valid @RequestBody CreateLessonRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminCourseService.createLesson(levelId, request));
    }

    @PostMapping("/levels/{levelId}/assessments")
    public ResponseEntity<Map<String, Object>> createAssessment(
            @PathVariable Long levelId, @Valid @RequestBody CreateAssessmentRequest request) {
        Long id = adminCourseService.createAssessment(levelId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", id));
    }

    @PostMapping("/assessments/{assessmentId}/questions")
    public ResponseEntity<Map<String, Object>> addQuestion(
            @PathVariable Long assessmentId, @Valid @RequestBody CreateQuestionRequest request) {
        Long id = adminCourseService.addQuestion(assessmentId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", id));
    }

    @PutMapping("/levels/{id}")
    public ResponseEntity<Map<String, Object>> updateLevel(
            @PathVariable Long id, @Valid @RequestBody CreateLevelRequest request) {
        return ResponseEntity.ok(adminCourseService.updateLevel(id, request));
    }

    @PutMapping("/lessons/{id}")
    public ResponseEntity<LessonResponse> updateLesson(
            @PathVariable Long id, @Valid @RequestBody CreateLessonRequest request) {
        return ResponseEntity.ok(adminCourseService.updateLesson(id, request));
    }

    @GetMapping("/assessments/{assessmentId}/questions")
    public ResponseEntity<List<Map<String, Object>>> listQuestions(@PathVariable Long assessmentId) {
        return ResponseEntity.ok(adminCourseService.listQuestionsForAdmin(assessmentId));
    }

    @PutMapping("/questions/{id}")
    public ResponseEntity<Map<String, Object>> updateQuestion(
            @PathVariable Long id, @Valid @RequestBody CreateQuestionRequest request) {
        return ResponseEntity.ok(adminCourseService.updateQuestion(id, request));
    }
}
