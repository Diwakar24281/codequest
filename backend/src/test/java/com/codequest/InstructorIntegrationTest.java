package com.codequest;

import com.codequest.ai.AiCompletionRequest;
import com.codequest.ai.AiCompletionResponse;
import com.codequest.ai.AiProvider;
import com.codequest.entity.Lesson;
import com.codequest.entity.Role;
import com.codequest.entity.User;
import com.codequest.repository.LessonRepository;
import com.codequest.repository.UserRepository;
import com.codequest.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InstructorIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private LessonRepository lessonRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @MockBean
    private AiProvider aiProvider;

    private String token;
    private Lesson lesson;

    @BeforeEach
    void setUp() {
        User student = userRepository.findByEmailIgnoreCase("instructor_student@codequest.dev").orElseGet(() -> {
            User u = new User();
            u.setEmail("instructor_student@codequest.dev");
            u.setFullName("Instructor Student");
            u.setPasswordHash(passwordEncoder.encode("Password123!"));
            u.setRole(Role.STUDENT);
            return userRepository.save(u);
        });
        token = jwtService.generateToken(student);
        lesson = lessonRepository.findAll().stream().findFirst().orElseThrow();
    }

    @Test
    void requiresAuthAndSynthesizesTimelineWhenNotGenerated() throws Exception {
        lesson.setInstructorTimelineJson(null);
        lessonRepository.save(lesson);

        mockMvc.perform(get("/api/instructor/lessons/" + lesson.getId() + "/timeline"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/instructor/lessons/" + lesson.getId() + "/timeline")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lessonId").value(lesson.getId()))
                .andExpect(jsonPath("$.steps.length()").value(greaterThanOrEqualTo(2)));
    }

    @Test
    void generatesAndPersistsAiTimelineAndHandles503WhenOffline() throws Exception {
        when(aiProvider.generate(any(AiCompletionRequest.class)))
                .thenReturn(AiCompletionResponse.unavailable("ollama", "llama3.2:3b", "Ollama offline"))
                .thenReturn(AiCompletionResponse.ok("ollama", "llama3.2:3b", """
                        [
                          {
                            "stepIndex": 0,
                            "title": "AI Intro",
                            "narration": "Let us explore this concept together.",
                            "visualType": "CONCEPT_CARD",
                            "visualPayload": {"bullets": ["Point 1", "Point 2"]},
                            "durationMs": 4500,
                            "avatarCue": "EXPLAIN"
                          }
                        ]
                        """));

        mockMvc.perform(post("/api/instructor/lessons/" + lesson.getId() + "/generate")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isServiceUnavailable());

        mockMvc.perform(post("/api/instructor/lessons/" + lesson.getId() + "/generate")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiGenerated").value(true))
                .andExpect(jsonPath("$.steps[0].title").value("AI Intro"));

        mockMvc.perform(get("/api/instructor/lessons/" + lesson.getId() + "/timeline")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiGenerated").value(true))
                .andExpect(jsonPath("$.steps[0].title").value("AI Intro"));
    }
}
