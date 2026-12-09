package com.codequest;

import com.codequest.ai.AiCompletionRequest;
import com.codequest.ai.AiCompletionResponse;
import com.codequest.ai.AiProvider;
import com.codequest.entity.Lesson;
import com.codequest.entity.Role;
import com.codequest.entity.User;
import com.codequest.repository.LessonRepository;
import com.codequest.repository.TutorConversationRepository;
import com.codequest.repository.TutorMessageRepository;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TutorIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private LessonRepository lessonRepository;
    @Autowired private TutorConversationRepository conversationRepository;
    @Autowired private TutorMessageRepository messageRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private CircuitBreakerRegistry circuitBreakerRegistry;

    @MockBean
    private AiProvider aiProvider;

    private User studentA;
    private User studentB;
    private User adminUser;
    private String tokenA;
    private String tokenB;
    private String tokenAdmin;
    private Lesson seededLesson;

    @BeforeEach
    void setUp() {
        circuitBreakerRegistry.circuitBreaker("aiTutor").reset();
        studentA = ensureUser("tutor_student_a@codequest.dev", "Tutor Student A", Role.STUDENT);
        studentB = ensureUser("tutor_student_b@codequest.dev", "Tutor Student B", Role.STUDENT);
        adminUser = ensureUser("tutor_admin@codequest.dev", "Tutor Admin", Role.ADMIN);
        tokenA = jwtService.generateToken(studentA);
        tokenB = jwtService.generateToken(studentB);
        tokenAdmin = jwtService.generateToken(adminUser);
        seededLesson = lessonRepository.findAll().stream().findFirst().orElseThrow();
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
    void tutorEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/tutor/conversations"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createAndFollowUpConversationIncludesLessonHistoryAndCodeContext() throws Exception {
        when(aiProvider.generate(any(AiCompletionRequest.class)))
                .thenReturn(AiCompletionResponse.ok("ollama", "llama3.2:3b", "Check your loop condition."))
                .thenReturn(AiCompletionResponse.ok("ollama", "llama3.2:3b", "Yes, range(5) stops at 4."));

        MvcResult createResult = mockMvc.perform(post("/api/tutor/conversations")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "lessonId", seededLesson.getId(),
                                "message", "Why does my loop skip the last element?",
                                "codeContext", "for i in range(5): print(i)"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lessonId").value(seededLesson.getId()))
                .andExpect(jsonPath("$.lessonTitle").value(seededLesson.getTitle()))
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[0].sender").value("USER"))
                .andExpect(jsonPath("$.messages[1].sender").value("ASSISTANT"))
                .andExpect(jsonPath("$.messages[1].messageText").value("Check your loop condition."))
                .andReturn();

        JsonNode created = objectMapper.readTree(createResult.getResponse().getContentAsString());
        long convId = created.get("id").asLong();

        mockMvc.perform(post("/api/tutor/conversations/" + convId + "/messages")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "So range(5) stops at 4?",
                                "codeContext", "print(list(range(5)))"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value(convId))
                .andExpect(jsonPath("$.userMessage.sender").value("USER"))
                .andExpect(jsonPath("$.assistantMessage.messageText").value("Yes, range(5) stops at 4."))
                .andExpect(jsonPath("$.provider").value("ollama"));

        ArgumentCaptor<AiCompletionRequest> captor = ArgumentCaptor.forClass(AiCompletionRequest.class);
        verify(aiProvider, times(2)).generate(captor.capture());

        AiCompletionRequest firstCall = captor.getAllValues().get(0);
        assertThat(firstCall.userPrompt()).contains(seededLesson.getTitle());
        assertThat(firstCall.userPrompt()).contains("for i in range(5): print(i)");

        AiCompletionRequest secondCall = captor.getAllValues().get(1);
        assertThat(secondCall.userPrompt()).contains("Recent Conversation History");
        assertThat(secondCall.userPrompt()).contains("Why does my loop skip the last element?");
        assertThat(secondCall.userPrompt()).contains("Check your loop condition.");
        assertThat(secondCall.userPrompt()).contains("So range(5) stops at 4?");
        assertThat(secondCall.userPrompt()).contains("print(list(range(5)))");

        mockMvc.perform(get("/api/tutor/conversations/" + convId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(4));
    }

    @Test
    void enforcesOwnershipAndPreventsIdor() throws Exception {
        when(aiProvider.generate(any(AiCompletionRequest.class)))
                .thenReturn(AiCompletionResponse.ok("ollama", "llama3.2:3b", "Here is a hint."));

        MvcResult res = mockMvc.perform(post("/api/tutor/conversations")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "Private question"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        long convId = objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();

        // Student B cannot read, post, or delete Student A's conversation
        mockMvc.perform(get("/api/tutor/conversations/" + convId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/tutor/conversations/" + convId + "/messages")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("message", "Hijack"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/tutor/conversations/" + convId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        // Admin can read for moderation/support, but cannot post or delete
        mockMvc.perform(get("/api/tutor/conversations/" + convId)
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/tutor/conversations/" + convId + "/messages")
                        .header("Authorization", "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("message", "Admin hijack"))))
                .andExpect(status().isForbidden());

        // Owner can delete
        mockMvc.perform(delete("/api/tutor/conversations/" + convId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNoContent());

        assertThat(conversationRepository.findById(convId)).isEmpty();
    }

    @Test
    void returns503AndDoesNotPersistWhenAiUnavailable() throws Exception {
        long convCountBefore = conversationRepository.count();
        long msgCountBefore = messageRepository.count();
        when(aiProvider.generate(any(AiCompletionRequest.class)))
                .thenReturn(AiCompletionResponse.unavailable("ollama", "llama3.2:3b", "Ollama is offline"));

        mockMvc.perform(post("/api/tutor/conversations")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "Help me with recursion"
                        ))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));

        assertThat(conversationRepository.count()).isEqualTo(convCountBefore);
        assertThat(messageRepository.count()).isEqualTo(msgCountBefore);
    }
}
