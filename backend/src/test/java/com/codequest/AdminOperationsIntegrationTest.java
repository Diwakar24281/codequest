package com.codequest;

import com.codequest.entity.*;
import com.codequest.repository.AsyncJobRepository;
import com.codequest.repository.UserRepository;
import com.codequest.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminOperationsIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private AsyncJobRepository asyncJobRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private User student;
    private User admin;
    private String studentToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        student = ensureUser("ops_student@codequest.dev", "Ops Student", Role.STUDENT);
        admin = ensureUser("ops_admin@codequest.dev", "Ops Admin", Role.ADMIN);
        studentToken = jwtService.generateToken(student);
        adminToken = jwtService.generateToken(admin);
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
    void studentCannotAccessAdminOperationsEndpoints() throws Exception {
        mockMvc.perform(get("/api/admin/summary").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/jobs").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/circuit-breakers/codeSandbox/reset")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanMonitorPlatformManageUsersRetryJobsAndResetCircuitBreakers() throws Exception {
        mockMvc.perform(get("/api/admin/summary").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ADMIN_ACCESS_VERIFIED"))
                .andExpect(jsonPath("$.sandboxCircuitBreakerState").exists())
                .andExpect(jsonPath("$.aiTutorCircuitBreakerState").exists());

        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // Toggle student enabled off and back on
        mockMvc.perform(patch("/api/admin/users/" + student.getId() + "/enabled?enabled=false")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        mockMvc.perform(patch("/api/admin/users/" + student.getId() + "/enabled?enabled=true")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));

        // Guard against self-disable and self-demotion
        mockMvc.perform(patch("/api/admin/users/" + admin.getId() + "/enabled?enabled=false")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/api/admin/users/" + admin.getId() + "/role?role=STUDENT")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        // Admin job retry
        AsyncJob failedJob = new AsyncJob();
        failedJob.setUser(student);
        failedJob.setJobType(JobType.LESSON_GENERATION);
        failedJob.setStatus(JobStatus.FAILED);
        failedJob.setErrorMessage("Simulated timeout");
        failedJob = asyncJobRepository.save(failedJob);

        mockMvc.perform(get("/api/admin/jobs?status=FAILED").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/admin/jobs/" + failedJob.getId() + "/retry")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.retryCount").value(1));

        // Submissions, studio sources, and circuit breaker reset
        mockMvc.perform(get("/api/admin/submissions").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/studio/sources").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/admin/circuit-breakers/codeSandbox/reset")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("CLOSED"));

        mockMvc.perform(post("/api/admin/circuit-breakers/unknownCb/reset")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
    }
}
