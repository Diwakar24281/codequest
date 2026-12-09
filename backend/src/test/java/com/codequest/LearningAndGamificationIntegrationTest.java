package com.codequest;

import com.codequest.config.CacheConfig;
import com.codequest.entity.Role;
import com.codequest.entity.User;
import com.codequest.repository.UserRepository;
import com.codequest.repository.XpTransactionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LearningAndGamificationIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private XpTransactionRepository xpTransactionRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private CacheManager cacheManager;

    private String studentToken;
    private String adminToken;

    @BeforeEach
    void setup() throws Exception {
        userRepository.deleteAll();
        cacheManager.getCacheNames().forEach(name -> {
            var c = cacheManager.getCache(name);
            if (c != null) c.clear();
        });

        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Learner One",
                                "email", "learner@codequest.dev",
                                "password", "SecurePass123!",
                                "preferredLanguage", "PYTHON"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        studentToken = objectMapper.readTree(reg.getResponse().getContentAsString()).get("token").asText();

        User admin = new User();
        admin.setFullName("Course Admin");
        admin.setEmail("courseadmin@codequest.dev");
        admin.setPasswordHash(passwordEncoder.encode("AdminPass123!"));
        admin.setRole(Role.ADMIN);
        userRepository.save(admin);

        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "courseadmin@codequest.dev",
                                "password", "AdminPass123!"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        adminToken = objectMapper.readTree(adminLogin.getResponse().getContentAsString()).get("token").asText();
    }

    @Test
    void studentCanCompleteLessonTakeQuizEarnXpBadgesAndAppearOnLeaderboard() throws Exception {
        // Browse seeded courses
        mockMvc.perform(get("/api/courses?language=PYTHON")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Python Foundations"));

        // Complete lesson 1 -> +50 XP, FIRST_STEP badge
        mockMvc.perform(post("/api/lessons/1/complete")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newlyCompleted").value(true))
                .andExpect(jsonPath("$.xpAwarded").value(50))
                .andExpect(jsonPath("$.totalXp").value(50));

        // Idempotent re-completion -> 0 extra XP
        mockMvc.perform(post("/api/lessons/1/complete")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newlyCompleted").value(false))
                .andExpect(jsonPath("$.xpAwarded").value(0));

        // Fetch assessment 1 -> verify valid JSON options and no correctAnswer exposed
        MvcResult quizRes = mockMvc.perform(get("/api/assessments/1")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Python Variables Checkpoint"))
                .andExpect(jsonPath("$.questions.length()").value(2))
                .andReturn();

        String quizJson = quizRes.getResponse().getContentAsString();
        assertThat(quizJson).doesNotContain("correctAnswer");
        var quizTree = objectMapper.readTree(quizJson);
        for (var qNode : quizTree.get("questions")) {
            var parsedOpts = objectMapper.readTree(qNode.get("optionsJson").asText());
            assertThat(parsedOpts.isArray()).isTrue();
            assertThat(parsedOpts.size()).isGreaterThanOrEqualTo(2);
        }

        // Submit assessment 1 with both correct answers -> 100%, +150 XP, QUIZ_ACE badge
        mockMvc.perform(post("/api/assessments/1/submit")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "answers", Map.of(
                                        "1", "int('42')",
                                        "2", "int"
                                )
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scorePercent").value(100))
                .andExpect(jsonPath("$.passed").value(true))
                .andExpect(jsonPath("$.xpAwarded").value(150))
                .andExpect(jsonPath("$.totalXp").value(200));

        // Progress summary includes completed lesson, assessment, and badges
        mockMvc.perform(get("/api/progress")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedLessons").value(1))
                .andExpect(jsonPath("$.completedAssessments").value(1))
                .andExpect(jsonPath("$.badges.length()").value(2));

        // Leaderboard shows student
        mockMvc.perform(get("/api/leaderboard")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fullName").value("Learner One"))
                .andExpect(jsonPath("$[0].totalXp").value(200));
    }

    @Test
    void caffeineCacheCachesCoursesAndEvictsOnAdminCourseCreation() throws Exception {
        // Populate courses cache
        mockMvc.perform(get("/api/courses")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk());

        assertThat(cacheManager.getCache(CacheConfig.COURSES_CACHE)).isNotNull();
        assertThat(cacheManager.getCacheNames()).doesNotContain("users", "userProgress");

        // Student cannot create courses
        mockMvc.perform(post("/api/admin/courses")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Unauthorized Course",
                                "description", "Should fail",
                                "language", "JAVA",
                                "difficulty", "BEGINNER",
                                "published", true,
                                "sortOrder", 99
                        ))))
                .andExpect(status().isForbidden());

        // Admin creates a new published course -> evicts cache
        mockMvc.perform(post("/api/admin/courses")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Java Streams Mastery",
                                "description", "Functional Java 17",
                                "language", "JAVA",
                                "difficulty", "ADVANCED",
                                "published", true,
                                "sortOrder", 10
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Java Streams Mastery"));

        // Subsequent read reflects the newly created course immediately
        mockMvc.perform(get("/api/courses?language=JAVA&difficulty=ADVANCED")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Java Streams Mastery"));
    }

    @Test
    void firstQuizSubmissionAwards150XpAndRepeatedSubmissionsAwardZeroXp() throws Exception {
        String payload = objectMapper.writeValueAsString(Map.of(
                "answers", Map.of(
                        "1", "int('42')",
                        "2", "int"
                )
        ));

        // First successful submission -> exactly +150 XP
        mockMvc.perform(post("/api/assessments/1/submit")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scorePercent").value(100))
                .andExpect(jsonPath("$.passed").value(true))
                .andExpect(jsonPath("$.xpAwarded").value(150))
                .andExpect(jsonPath("$.totalXp").value(150));

        User learner = userRepository.findByEmailIgnoreCase("learner@codequest.dev").orElseThrow();
        var txsAfterFirst = xpTransactionRepository.findTop20ByUserIdOrderByCreatedAtDesc(learner.getId());
        assertThat(txsAfterFirst).hasSize(1);
        assertThat(txsAfterFirst.get(0).getAmount()).isEqualTo(150);

        // Repeated submission -> 0 additional XP, no extra XP transaction
        mockMvc.perform(post("/api/assessments/1/submit")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scorePercent").value(100))
                .andExpect(jsonPath("$.passed").value(true))
                .andExpect(jsonPath("$.xpAwarded").value(0))
                .andExpect(jsonPath("$.totalXp").value(150));

        var txsAfterSecond = xpTransactionRepository.findTop20ByUserIdOrderByCreatedAtDesc(learner.getId());
        assertThat(txsAfterSecond).hasSize(1);
    }

    @Test
    void adminUpdateOperationsEvictCachesAndStudentReceives403() throws Exception {
        // Create a dedicated course, level, and lesson for this test so seeded data stays untouched
        MvcResult createdCourseRes = mockMvc.perform(post("/api/admin/courses")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Cache Test Course",
                                "description", "Initial description",
                                "language", "PYTHON",
                                "difficulty", "BEGINNER",
                                "published", true,
                                "sortOrder", 50
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long courseId = objectMapper.readTree(createdCourseRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult createdLevelRes = mockMvc.perform(post("/api/admin/courses/" + courseId + "/levels")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Level 1",
                                "levelNumber", 1,
                                "xpReward", 100
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long levelId = objectMapper.readTree(createdLevelRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult createdLessonRes = mockMvc.perform(post("/api/admin/levels/" + levelId + "/lessons")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Initial Lesson",
                                "markdownContent", "# Initial",
                                "durationSeconds", 60,
                                "sortOrder", 1
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long lessonId = objectMapper.readTree(createdLessonRes.getResponse().getContentAsString()).get("id").asLong();

        // Populate courses, courseDetail, lessons, assessments, and leaderboard caches
        mockMvc.perform(get("/api/courses").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/courses/" + courseId).header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Cache Test Course"));
        mockMvc.perform(get("/api/lessons/" + lessonId).header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Initial Lesson"));
        mockMvc.perform(get("/api/assessments/1").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/leaderboard").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].totalXp").value(0));

        // Verify caches are populated
        assertThat(cacheManager.getCache(CacheConfig.COURSE_DETAIL_CACHE).get(courseId)).isNotNull();
        assertThat(cacheManager.getCache(CacheConfig.LESSONS_CACHE).get(lessonId)).isNotNull();
        assertThat(cacheManager.getCache(CacheConfig.ASSESSMENTS_CACHE).get(1L)).isNotNull();
        assertThat(cacheManager.getCache(CacheConfig.LEADERBOARD_CACHE).get("top20")).isNotNull();

        // Student receives 403 on admin CMS endpoints
        mockMvc.perform(get("/api/admin/courses/" + courseId).header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/courses/" + courseId)
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Hacked",
                                "description", "Hacked",
                                "language", "PYTHON",
                                "difficulty", "BEGINNER",
                                "published", true,
                                "sortOrder", 50
                        ))))
                .andExpect(status().isForbidden());

        // Admin updates course -> evicts courses & courseDetail caches
        mockMvc.perform(put("/api/admin/courses/" + courseId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Cache Test Course (Updated)",
                                "description", "Updated description",
                                "language", "PYTHON",
                                "difficulty", "BEGINNER",
                                "published", true,
                                "sortOrder", 50
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Cache Test Course (Updated)"));

        mockMvc.perform(get("/api/courses/" + courseId).header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Cache Test Course (Updated)"));

        // Admin updates lesson -> evicts lessons cache
        mockMvc.perform(put("/api/admin/lessons/" + lessonId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Updated Lesson",
                                "markdownContent", "# Updated",
                                "durationSeconds", 120,
                                "sortOrder", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Updated Lesson"));

        mockMvc.perform(get("/api/lessons/" + lessonId).header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Updated Lesson"));

        // Student earns XP -> evicts leaderboard cache
        mockMvc.perform(post("/api/lessons/" + lessonId + "/complete").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/leaderboard").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].totalXp").value(50));
    }
}
