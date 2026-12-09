package com.codequest.service;

import com.codequest.dto.AssessmentSubmissionRequest;
import com.codequest.dto.AssessmentSubmissionResponse;
import com.codequest.dto.GamificationDtos.LessonCompleteResponse;
import com.codequest.dto.GamificationDtos.ProgressSummaryDto;
import com.codequest.entity.*;
import com.codequest.exception.ResourceNotFoundException;
import com.codequest.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class LearningProgressService {

    private static final int LESSON_COMPLETION_XP = 50;

    private final UserRepository userRepository;
    private final LessonRepository lessonRepository;
    private final AssessmentRepository assessmentRepository;
    private final QuestionRepository questionRepository;
    private final UserProgressRepository userProgressRepository;
    private final GamificationService gamificationService;

    public LearningProgressService(
            UserRepository userRepository,
            LessonRepository lessonRepository,
            AssessmentRepository assessmentRepository,
            QuestionRepository questionRepository,
            UserProgressRepository userProgressRepository,
            GamificationService gamificationService) {
        this.userRepository = userRepository;
        this.lessonRepository = lessonRepository;
        this.assessmentRepository = assessmentRepository;
        this.questionRepository = questionRepository;
        this.userProgressRepository = userProgressRepository;
        this.gamificationService = gamificationService;
    }

    @Transactional
    public LessonCompleteResponse completeLesson(String userEmail, Long lessonId) {
        User user = userRepository.findByEmailIgnoreCase(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson not found: " + lessonId));

        UserProgress progress = userProgressRepository.findByUserIdAndLessonId(user.getId(), lessonId)
                .orElseGet(() -> {
                    UserProgress p = new UserProgress();
                    p.setUser(user);
                    p.setLesson(lesson);
                    return p;
                });

        boolean newlyCompleted = progress.getStatus() != ProgressStatus.COMPLETED;
        int xpAwarded = 0;

        if (newlyCompleted) {
            progress.setStatus(ProgressStatus.COMPLETED);
            progress.setCompletedAt(Instant.now());
            userProgressRepository.save(progress);

            xpAwarded = LESSON_COMPLETION_XP;
            gamificationService.awardXpAndUpdateStreak(user, xpAwarded, "Completed lesson: " + lesson.getTitle());
            gamificationService.unlockBadgeIfPresent(user, "FIRST_STEP");
        }

        return new LessonCompleteResponse(
                lessonId,
                newlyCompleted,
                xpAwarded,
                user.getTotalXp(),
                user.getCurrentLevel(),
                user.getCurrentStreak()
        );
    }

    @Transactional
    public AssessmentSubmissionResponse submitAssessment(
            String userEmail, Long assessmentId, AssessmentSubmissionRequest request) {
        User user = userRepository.findByEmailIgnoreCase(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment not found: " + assessmentId));
        List<Question> questions = questionRepository.findByAssessmentIdOrderByIdAsc(assessmentId);
        if (questions.isEmpty()) {
            throw new IllegalArgumentException("Assessment has no questions configured");
        }

        int correctCount = 0;
        List<AssessmentSubmissionResponse.QuestionResultDto> results = new ArrayList<>();
        for (Question q : questions) {
            String submitted = request.answers().getOrDefault(q.getId(), "").trim();
            String expected = q.getCorrectAnswer() != null ? q.getCorrectAnswer().trim() : "";
            boolean isCorrect = !expected.isEmpty() && submitted.equalsIgnoreCase(expected);
            if (isCorrect) {
                correctCount++;
            }
            results.add(new AssessmentSubmissionResponse.QuestionResultDto(
                    q.getId(), isCorrect, q.getExplanation()));
        }

        int scorePercent = (int) Math.round((correctCount * 100.0) / questions.size());
        boolean passed = scorePercent >= assessment.getPassingScore();

        UserProgress progress = userProgressRepository.findByUserIdAndAssessmentId(user.getId(), assessmentId)
                .orElseGet(() -> {
                    UserProgress p = new UserProgress();
                    p.setUser(user);
                    p.setAssessment(assessment);
                    return p;
                });

        boolean alreadyCompleted = progress.getStatus() == ProgressStatus.COMPLETED;
        int prevBest = progress.getBestScore() != null ? progress.getBestScore() : 0;
        progress.setBestScore(Math.max(prevBest, scorePercent));

        int xpAwarded = 0;
        if (passed && !alreadyCompleted) {
            progress.setStatus(ProgressStatus.COMPLETED);
            progress.setCompletedAt(Instant.now());
            xpAwarded = assessment.getXpReward();
            gamificationService.awardXpAndUpdateStreak(user, xpAwarded, "Passed assessment: " + assessment.getTitle());
        } else if (!alreadyCompleted) {
            progress.setStatus(ProgressStatus.IN_PROGRESS);
        }
        userProgressRepository.save(progress);

        if (passed && scorePercent >= 80) {
            gamificationService.unlockBadgeIfPresent(user, "QUIZ_ACE");
        }

        return new AssessmentSubmissionResponse(
                assessmentId,
                scorePercent,
                passed,
                xpAwarded,
                user.getTotalXp(),
                user.getCurrentLevel(),
                results
        );
    }

    @Transactional(readOnly = true)
    public ProgressSummaryDto getUserProgressSummary(String userEmail) {
        User user = userRepository.findByEmailIgnoreCase(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        long completedLessons = userProgressRepository
                .countByUserIdAndLessonIsNotNullAndStatus(user.getId(), ProgressStatus.COMPLETED);
        long completedAssessments = userProgressRepository
                .countByUserIdAndAssessmentIsNotNullAndStatus(user.getId(), ProgressStatus.COMPLETED);

        return new ProgressSummaryDto(
                user.getTotalXp(),
                user.getCurrentLevel(),
                user.getCurrentStreak(),
                completedLessons,
                completedAssessments,
                gamificationService.getUserBadges(user.getId())
        );
    }
}
