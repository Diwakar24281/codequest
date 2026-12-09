package com.codequest.controller;

import com.codequest.dto.AssessmentDetailResponse;
import com.codequest.dto.CourseDetailResponse;
import com.codequest.dto.CourseSummaryResponse;
import com.codequest.dto.LessonResponse;
import com.codequest.entity.ProgrammingLanguage;
import com.codequest.entity.SkillTier;
import com.codequest.service.CourseService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class CourseController {

    private final CourseService courseService;

    public CourseController(CourseService courseService) {
        this.courseService = courseService;
    }

    @GetMapping("/courses")
    public ResponseEntity<List<CourseSummaryResponse>> listCourses(
            @RequestParam(required = false) ProgrammingLanguage language,
            @RequestParam(required = false) SkillTier difficulty) {
        return ResponseEntity.ok(courseService.listPublishedCourses(language, difficulty));
    }

    @GetMapping("/courses/{id}")
    public ResponseEntity<CourseDetailResponse> getCourse(@PathVariable Long id) {
        return ResponseEntity.ok(courseService.getPublishedCourseDetail(id));
    }

    @GetMapping("/lessons/{id}")
    public ResponseEntity<LessonResponse> getLesson(@PathVariable Long id) {
        return ResponseEntity.ok(courseService.getLesson(id));
    }

    @GetMapping("/assessments/{id}")
    public ResponseEntity<AssessmentDetailResponse> getAssessment(@PathVariable Long id) {
        return ResponseEntity.ok(courseService.getAssessmentForStudent(id));
    }
}
