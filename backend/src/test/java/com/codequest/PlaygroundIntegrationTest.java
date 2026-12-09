package com.codequest;

import com.codequest.entity.CodeSubmission;
import com.codequest.entity.Role;
import com.codequest.entity.SubmissionStatus;
import com.codequest.entity.User;
import com.codequest.exception.SandboxSaturatedException;
import com.codequest.exception.SandboxUnavailableException;
import com.codequest.repository.CodeSubmissionRepository;
import com.codequest.repository.UserRepository;
import com.codequest.security.JwtService;
import com.codequest.service.SandboxClient;
import com.codequest.service.SandboxClient.SandboxExecutionResult;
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
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlaygroundIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private CodeSubmissionRepository submissionRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private CircuitBreakerRegistry circuitBreakerRegistry;

    @MockBean
    private SandboxClient sandboxClient;

    private User studentA;
    private User studentB;
    private User adminUser;
    private String tokenA;
    private String tokenB;
    private String tokenAdmin;

    @BeforeEach
    void setUp() {
        circuitBreakerRegistry.circuitBreaker("codeSandbox").reset();
        studentA = ensureUser("pg_student_a@codequest.dev", "Student A", Role.STUDENT);
        studentB = ensureUser("pg_student_b@codequest.dev", "Student B", Role.STUDENT);
        adminUser = ensureUser("pg_admin@codequest.dev", "Admin PG", Role.ADMIN);
        tokenA = jwtService.generateToken(studentA);
        tokenB = jwtService.generateToken(studentB);
        tokenAdmin = jwtService.generateToken(adminUser);
    }

    private User ensureUser(String email, String name, Role role) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            User u = new User();
            u.setEmail(email);
            u.setFullName(name);
            u.setPasswordHash(passwordEncoder.encode("Pass1234!"));
            u.setRole(role);
            return userRepository.save(u);
        });
    }

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/playground/run")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"language\":\"PYTHON\",\"sourceCode\":\"print(1)\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/playground/submissions"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void runsPythonWithExpectedOutputAndDoesNotAwardXp() throws Exception {
        int initialXp = studentA.getTotalXp();
        when(sandboxClient.execute(any(), anyString(), anyString()))
                .thenReturn(new SandboxExecutionResult(SubmissionStatus.SUCCESS, "hello\r\n", "", null, 42));

        String body = objectMapper.writeValueAsString(Map.of(
                "language", "PYTHON",
                "sourceCode", "print('hello')",
                "expectedOutput", "hello"
        ));

        mockMvc.perform(post("/api/playground/run")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.passed").value(true))
                .andExpect(jsonPath("$.executionMs").value(42));

        User refreshed = userRepository.findById(studentA.getId()).orElseThrow();
        assertThat(refreshed.getTotalXp()).isEqualTo(initialXp);
    }

    @Test
    void returnsJavaCompileError() throws Exception {
        when(sandboxClient.execute(any(), anyString(), anyString()))
                .thenReturn(new SandboxExecutionResult(SubmissionStatus.COMPILE_ERROR, "", "Main.java:1: error", "Main.java:1: error", 110));

        String body = objectMapper.writeValueAsString(Map.of(
                "language", "JAVA",
                "sourceCode", "public class Main {}"
        ));

        mockMvc.perform(post("/api/playground/run")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPILE_ERROR"))
                .andExpect(jsonPath("$.passed").value(false))
                .andExpect(jsonPath("$.compileError").value("Main.java:1: error"));
    }

    @Test
    void evaluatesMultipleTestCasesAndEnforcesOwnership() throws Exception {
        when(sandboxClient.execute(any(), anyString(), eq("2\n")))
                .thenReturn(new SandboxExecutionResult(SubmissionStatus.SUCCESS, "4\n", "", null, 20));
        when(sandboxClient.execute(any(), anyString(), eq("3\n")))
                .thenReturn(new SandboxExecutionResult(SubmissionStatus.SUCCESS, "5\n", "", null, 22));

        String body = objectMapper.writeValueAsString(Map.of(
                "language", "PYTHON",
                "sourceCode", "x = int(input()); print(x * 2)",
                "testCases", List.of(
                        Map.of("stdin", "2\n", "expectedOutput", "4"),
                        Map.of("stdin", "3\n", "expectedOutput", "6")
                )
        ));

        MvcResult result = mockMvc.perform(post("/api/playground/run")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.passed").value(false))
                .andExpect(jsonPath("$.testResults.length()").value(2))
                .andExpect(jsonPath("$.testResults[0].passed").value(true))
                .andExpect(jsonPath("$.testResults[1].passed").value(false))
                .andReturn();

        Long submissionId = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("submissionId").asLong();

        // Owner can view detail
        mockMvc.perform(get("/api/playground/submissions/" + submissionId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(submissionId));

        // Admin can view detail
        mockMvc.perform(get("/api/playground/submissions/" + submissionId)
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(submissionId));

        // Other student receives 403
        mockMvc.perform(get("/api/playground/submissions/" + submissionId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());
    }

    @Test
    void returns503AndOpensCircuitBreakerWhenSandboxUnavailable() throws Exception {
        when(sandboxClient.execute(any(), anyString(), anyString()))
                .thenThrow(new SandboxUnavailableException("Sandbox down"));

        String body = objectMapper.writeValueAsString(Map.of(
                "language", "PYTHON",
                "sourceCode", "print(1)"
        ));

        // minimumNumberOfCalls is 5; trigger 5 failures to open circuit breaker
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/playground/run")
                            .header("Authorization", "Bearer " + tokenA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isServiceUnavailable());
        }

        // 6th call should fail fast via open circuit breaker without invoking sandboxClient again
        mockMvc.perform(post("/api/playground/run")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isServiceUnavailable());

        verify(sandboxClient, times(5)).execute(any(), anyString(), anyString());

        List<CodeSubmission> subs = submissionRepository.findTop20ByUserIdOrderByCreatedAtDescIdDesc(studentA.getId());
        assertThat(subs).isNotEmpty();
        assertThat(subs.get(0).getStatus()).isEqualTo(SubmissionStatus.SANDBOX_UNAVAILABLE);
        assertThat(subs.get(0).isPassed()).isFalse();
    }

    @Test
    void returns429WhenSandboxSaturated() throws Exception {
        when(sandboxClient.execute(any(), anyString(), anyString()))
                .thenThrow(new SandboxSaturatedException("Busy"));

        String body = objectMapper.writeValueAsString(Map.of(
                "language", "PYTHON",
                "sourceCode", "print(1)"
        ));

        mockMvc.perform(post("/api/playground/run")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isTooManyRequests());
    }
}
