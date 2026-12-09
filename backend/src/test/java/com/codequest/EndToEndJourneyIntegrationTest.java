package com.codequest;

import com.codequest.ai.AiCompletionRequest;
import com.codequest.ai.AiCompletionResponse;
import com.codequest.ai.AiProvider;
import com.codequest.entity.ProgrammingLanguage;
import com.codequest.entity.Role;
import com.codequest.entity.SubmissionStatus;
import com.codequest.entity.User;
import com.codequest.repository.UserRepository;
import com.codequest.security.JwtService;
import com.codequest.service.SandboxClient;
import com.codequest.service.SandboxClient.SandboxExecutionResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EndToEndJourneyIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private CircuitBreakerRegistry circuitBreakerRegistry;

    @MockBean private SandboxClient sandboxClient;
    @MockBean private AiProvider aiProvider;

    @BeforeEach
    void setUp() {
        circuitBreakerRegistry.circuitBreaker("codeSandbox").reset();
        circuitBreakerRegistry.circuitBreaker("aiTutor").reset();
    }

    @Test
    void fullStudentAndAdminJourneyEndToEnd() throws Exception {
        when(sandboxClient.execute(any(ProgrammingLanguage.class), anyString(), anyString()))
                .thenReturn(new SandboxExecutionResult(SubmissionStatus.SUCCESS, "42\n", "", null, 18));
        when(aiProvider.generate(any(AiCompletionRequest.class)))
                .thenReturn(AiCompletionResponse.ok("ollama", "llama3.2:3b", "Great question! Use a base case."))
                .thenReturn(AiCompletionResponse.ok("ollama", "llama3.2:3b", "Yes, that stops recursion."))
                .thenReturn(AiCompletionResponse.ok("ollama", "llama3.2:3b", "{\"summary\":\"Loops repeat steps.\",\"keyPoints\":[\"for\",\"while\"]}"));

        // 1. Register new student
        MvcResult regRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "E2E Learner",
                                "email", "e2e_learner@codequest.dev",
                                "password", "StrongPass123!",
                                "preferredLanguage", "PYTHON"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andReturn();

        JsonNode regJson = objectMapper.readTree(regRes.getResponse().getContentAsString());
        String token = regJson.get("token").asText();
        long userId = regJson.get("user").get("id").asLong();

        // 2. Browse courses -> course detail -> lesson -> AI instructor timeline -> complete lesson
        MvcResult coursesRes = mockMvc.perform(get("/api/courses").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        long courseId = objectMapper.readTree(coursesRes.getResponse().getContentAsString()).get(0).get("id").asLong();

        MvcResult courseDetailRes = mockMvc.perform(get("/api/courses/" + courseId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        long lessonId = objectMapper.readTree(courseDetailRes.getResponse().getContentAsString())
                .get("levels").get(0).get("lessons").get(0).get("id").asLong();

        mockMvc.perform(get("/api/instructor/lessons/" + lessonId + "/timeline")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lessonId").value(lessonId));

        mockMvc.perform(post("/api/lessons/" + lessonId + "/complete")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.xpAwarded").value(50));

        // 3. Run Playground code
        mockMvc.perform(post("/api/playground/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "language", "PYTHON",
                                "sourceCode", "print(42)",
                                "expectedOutput", "42"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.passed").value(true));

        // 4. AI Tutor conversation + follow-up
        MvcResult tutorRes = mockMvc.perform(post("/api/tutor/conversations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "lessonId", lessonId,
                                "message", "How does recursion stop?"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long convId = objectMapper.readTree(tutorRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/tutor/conversations/" + convId + "/messages")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "Got it, thanks!"
                        ))))
                .andExpect(status().isOk());

        // 5. AI Studio source + async job generation
        MvcResult srcRes = mockMvc.perform(post("/api/studio/sources/text")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "E2E Loops",
                                "content", "For loops iterate over sequences."
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long sourceId = objectMapper.readTree(srcRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult jobRes = mockMvc.perform(post("/api/studio/sources/" + sourceId + "/generate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("materialTypes", List.of("NOTES")))))
                .andExpect(status().isAccepted())
                .andReturn();
        long jobId = objectMapper.readTree(jobRes.getResponse().getContentAsString()).get("id").asLong();

        String status = "QUEUED";
        for (int i = 0; i < 30; i++) {
            MvcResult poll = mockMvc.perform(get("/api/jobs/" + jobId).header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andReturn();
            status = objectMapper.readTree(poll.getResponse().getContentAsString()).get("status").asText();
            if ("COMPLETED".equals(status) || "FAILED".equals(status)) break;
            Thread.sleep(50);
        }
        assertThat(status).isEqualTo("COMPLETED");

        // 6. Leaderboard check
        mockMvc.perform(get("/api/leaderboard").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // 7. Admin disables user -> existing JWT immediately rejected
        User admin = userRepository.findByEmailIgnoreCase("e2e_admin@codequest.dev").orElseGet(() -> {
            User u = new User();
            u.setEmail("e2e_admin@codequest.dev");
            u.setFullName("E2E Admin");
            u.setPasswordHash(passwordEncoder.encode("AdminPass123!"));
            u.setRole(Role.ADMIN);
            return userRepository.save(u);
        });
        String adminToken = jwtService.generateToken(admin);

        mockMvc.perform(patch("/api/admin/users/" + userId + "/enabled?enabled=false")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }
}
