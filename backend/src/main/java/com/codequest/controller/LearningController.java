package com.codequest.controller;

import com.codequest.dto.AssessmentSubmissionRequest;
import com.codequest.dto.AssessmentSubmissionResponse;
import com.codequest.dto.GamificationDtos.LeaderboardEntryDto;
import com.codequest.dto.GamificationDtos.LessonCompleteResponse;
import com.codequest.dto.GamificationDtos.ProgressSummaryDto;
import com.codequest.service.GamificationService;
import com.codequest.service.LearningProgressService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class LearningController {

    private final LearningProgressService learningProgressService;
    private final GamificationService gamificationService;

    public LearningController(
            LearningProgressService learningProgressService,
            GamificationService gamificationService) {
        this.learningProgressService = learningProgressService;
        this.gamificationService = gamificationService;
    }

    @GetMapping("/progress")
    public ResponseEntity<ProgressSummaryDto> getProgress(Authentication authentication) {
        return ResponseEntity.ok(learningProgressService.getUserProgressSummary(authentication.getName()));
    }

    @PostMapping("/lessons/{id}/complete")
    public ResponseEntity<LessonCompleteResponse> completeLesson(
            @PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(learningProgressService.completeLesson(authentication.getName(), id));
    }

    @PostMapping("/assessments/{id}/submit")
    public ResponseEntity<AssessmentSubmissionResponse> submitAssessment(
            @PathVariable Long id,
            @Valid @RequestBody AssessmentSubmissionRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(learningProgressService.submitAssessment(authentication.getName(), id, request));
    }

    @GetMapping("/leaderboard")
    public ResponseEntity<List<LeaderboardEntryDto>> getLeaderboard() {
        return ResponseEntity.ok(gamificationService.getLeaderboard());
    }
}
