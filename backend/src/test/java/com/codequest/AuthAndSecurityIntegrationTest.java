package com.codequest;

import com.codequest.entity.ProgrammingLanguage;
import com.codequest.entity.Role;
import com.codequest.entity.User;
import com.codequest.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${codequest.security.jwt-secret}")
    private String jwtSecret;

    @BeforeEach
    void cleanDb() {
        userRepository.deleteAll();
    }

    @Test
    void healthEndpointReportsDatabaseUpAndHandlesUnavailableOllamaGracefully() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database.status").value("UP"))
                .andExpect(jsonPath("$.ai.provider").value("ollama"));
    }

    @Test
    void registerHashesPasswordAndAssignsStudentRoleAndAllowsLogin() throws Exception {
        Map<String, Object> registerPayload = Map.of(
                "fullName", "Ada Lovelace",
                "email", "ada@codequest.dev",
                "password", "SecurePass123!",
                "preferredLanguage", "PYTHON"
        );

        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.email").value("ada@codequest.dev"))
                .andExpect(jsonPath("$.user.role").value("STUDENT"))
                .andReturn();

        User saved = userRepository.findByEmailIgnoreCase("ada@codequest.dev").orElseThrow();
        assertThat(saved.getPasswordHash()).isNotEqualTo("SecurePass123!");
        assertThat(passwordEncoder.matches("SecurePass123!", saved.getPasswordHash())).isTrue();

        // Duplicate registration returns 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerPayload)))
                .andExpect(status().isConflict());

        // Login with valid credentials
        Map<String, String> loginPayload = Map.of(
                "email", "ada@codequest.dev",
                "password", "SecurePass123!"
        );
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginPayload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();

        JsonNode json = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String token = json.get("token").asText();

        // Student can access /api/auth/me
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ada@codequest.dev"));

        // Student CANNOT access /api/admin/summary (403 Forbidden with JSON ApiError)
        mockMvc.perform(get("/api/admin/summary")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    void missingInvalidAndExpiredTokensReturn401Unauthorized() throws Exception {
        // 1. Missing token
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"));

        // 2. Malformed/invalid token
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer invalid.expired.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // 3. Expired JWT token
        String expiredToken = Jwts.builder()
                .subject("expired@codequest.dev")
                .issuedAt(new Date(System.currentTimeMillis() - 120_000))
                .expiration(new Date(System.currentTimeMillis() - 60_000))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void loginWithWrongPasswordReturns401() throws Exception {
        User user = new User();
        user.setFullName("Grace Hopper");
        user.setEmail("grace@codequest.dev");
        user.setPasswordHash(passwordEncoder.encode("RightPass123!"));
        user.setRole(Role.STUDENT);
        user.setPreferredLanguage(ProgrammingLanguage.JAVA);
        userRepository.save(user);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "grace@codequest.dev",
                                "password", "WrongPass!"
                        ))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminUserCanAccessAdminSummaryEndpoint() throws Exception {
        User admin = new User();
        admin.setFullName("Admin User");
        admin.setEmail("admin@codequest.dev");
        admin.setPasswordHash(passwordEncoder.encode("AdminPass123!"));
        admin.setRole(Role.ADMIN);
        userRepository.save(admin);

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "admin@codequest.dev",
                                "password", "AdminPass123!"
                        ))))
                .andExpect(status().isOk())
                .andReturn();

        String token = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("token").asText();

        mockMvc.perform(get("/api/admin/summary")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ADMIN_ACCESS_VERIFIED"));
    }

    @Test
    void registerIgnoresInjectedAdminRoleAndAssignsStudent() throws Exception {
        Map<String, Object> payload = Map.of(
                "fullName", "Privilege Test",
                "email", "priv@codequest.dev",
                "password", "SecurePass123!",
                "role", "ADMIN"
        );

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("STUDENT"));

        User saved = userRepository.findByEmailIgnoreCase("priv@codequest.dev").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.STUDENT);
    }

    @Test
    void invalidRegistrationPayloadReturns400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "",
                                "email", "not-an-email",
                                "password", "123"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }
}
