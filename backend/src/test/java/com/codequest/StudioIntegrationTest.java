package com.codequest;

import com.codequest.ai.AiCompletionRequest;
import com.codequest.ai.AiCompletionResponse;
import com.codequest.ai.AiProvider;
import com.codequest.entity.Role;
import com.codequest.entity.User;
import com.codequest.repository.UserRepository;
import com.codequest.security.JwtService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StudioIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private CircuitBreakerRegistry circuitBreakerRegistry;

    @MockBean
    private AiProvider aiProvider;

    private User studentA;
    private User studentB;
    private String tokenA;
    private String tokenB;

    @BeforeEach
    void setUp() {
        circuitBreakerRegistry.circuitBreaker("aiTutor").reset();
        studentA = ensureUser("studio_a@codequest.dev", "Studio Student A", Role.STUDENT);
        studentB = ensureUser("studio_b@codequest.dev", "Studio Student B", Role.STUDENT);
        tokenA = jwtService.generateToken(studentA);
        tokenB = jwtService.generateToken(studentB);
    }

    private User ensureUser(String email, String name, Role role) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            User u = new User();
            u.setEmail(email);
            u.setFullName(name);
            u.setPasswordHash(passwordEncoder.encode("Password123!"));
            u.setRole(role);
            return userRepository.save(u);
        });
    }

    @Test
    void uploadValidationAndUrlSsrfProtection() throws Exception {
        MockMultipartFile validFile = new MockMultipartFile(
                "file", "notes.md", "text/markdown",
                "# Python Lists\nLists are mutable ordered sequences.".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/studio/sources/upload")
                        .file(validFile)
                        .param("title", "Python Lists Notes")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sourceType").value("UPLOAD"))
                .andExpect(jsonPath("$.title").value("Python Lists Notes"));

        MockMultipartFile badExt = new MockMultipartFile(
                "file", "malware.exe", "application/octet-stream",
                "MZ".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/studio/sources/upload")
                        .file(badExt)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/studio/sources/url")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "url", "http://127.0.0.1:8080/api/health"
                        ))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/studio/sources/url")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "url", "http://169.254.169.254/latest/meta-data"
                        ))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void asyncGenerationCreatesMaterialsWithSourceReferencesAndSupportsTutorFollowUpAndIdor() throws Exception {
        when(aiProvider.generate(any(AiCompletionRequest.class)))
                .thenReturn(AiCompletionResponse.ok("ollama", "llama3.2:3b",
                        "{\"summary\":\"Recursion solves problems by calling itself.\",\"keyPoints\":[\"Base case\",\"Recursive step\"],\"citedSections\":[\"Section 1\"]}"))
                .thenReturn(AiCompletionResponse.ok("ollama", "llama3.2:3b",
                        "{\"cards\":[{\"front\":\"What stops recursion?\",\"back\":\"Base case\"}],\"citedSections\":[\"Section 1\"]}"))
                .thenReturn(AiCompletionResponse.ok("ollama", "llama3.2:3b",
                        "A base case prevents infinite recursion, as noted in Section 1."));

        MvcResult sourceRes = mockMvc.perform(post("/api/studio/sources/text")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Recursion Fundamentals",
                                "content", "Recursion requires a base case and a recursive step that moves toward the base case."
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        long sourceId = objectMapper.readTree(sourceRes.getResponse().getContentAsString()).get("id").asLong();

        // Student B cannot access or generate from Student A's source
        mockMvc.perform(get("/api/studio/sources/" + sourceId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/studio/sources/" + sourceId + "/generate")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("materialTypes", List.of("NOTES")))))
                .andExpect(status().isForbidden());

        // Student A enqueues async generation
        MvcResult jobRes = mockMvc.perform(post("/api/studio/sources/" + sourceId + "/generate")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "materialTypes", List.of("NOTES", "FLASHCARDS")
                        ))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andReturn();

        long jobId = objectMapper.readTree(jobRes.getResponse().getContentAsString()).get("id").asLong();

        // Poll job until COMPLETED
        String status = "QUEUED";
        JsonNode jobJson = null;
        for (int attempt = 0; attempt < 30; attempt++) {
            MvcResult poll = mockMvc.perform(get("/api/jobs/" + jobId)
                            .header("Authorization", "Bearer " + tokenA))
                    .andExpect(status().isOk())
                    .andReturn();
            jobJson = objectMapper.readTree(poll.getResponse().getContentAsString());
            status = jobJson.get("status").asText();
            if ("COMPLETED".equals(status) || "FAILED".equals(status)) {
                break;
            }
            Thread.sleep(50);
        }
        assertThat(status).isEqualTo("COMPLETED");
        assertThat(jobJson.get("progressPercent").asInt()).isEqualTo(100);

        MvcResult srcDetailRes = mockMvc.perform(get("/api/studio/sources/" + sourceId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.materials.length()").value(2))
                .andReturn();

        long materialId = objectMapper.readTree(srcDetailRes.getResponse().getContentAsString())
                .get("materials").get(0).get("id").asLong();

        mockMvc.perform(get("/api/studio/materials/" + materialId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.references.length()").value(1))
                .andExpect(jsonPath("$.references[0].sectionLabel").value("Section 1"));

        // Student B cannot access material or attach it to Tutor
        mockMvc.perform(get("/api/studio/materials/" + materialId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/tutor/conversations")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "materialId", materialId,
                                "message", "Leak this"
                        ))))
                .andExpect(status().isForbidden());

        // Student A starts grounded follow-up Q&A on materialId
        mockMvc.perform(post("/api/tutor/conversations")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "materialId", materialId,
                                "message", "Why is the base case important?"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.materialId").value(materialId))
                .andExpect(jsonPath("$.messages[1].messageText").value("A base case prevents infinite recursion, as noted in Section 1."));

        ArgumentCaptor<AiCompletionRequest> captor = ArgumentCaptor.forClass(AiCompletionRequest.class);
        verify(aiProvider, times(3)).generate(captor.capture());
        AiCompletionRequest tutorCall = captor.getAllValues().get(2);
        assertThat(tutorCall.userPrompt()).contains("Studio Material Context");
        assertThat(tutorCall.userPrompt()).contains("Source References:");
        assertThat(tutorCall.userPrompt()).contains("Section 1");
    }
}
