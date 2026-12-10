package com.codequest;

import com.codequest.entity.ProgrammingLanguage;
import com.codequest.exception.SandboxUnavailableException;
import com.codequest.security.JwtService;
import com.codequest.service.SandboxClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RenderDeploymentConfigTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private Environment environment;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void actuatorHealthRespondsUpWithoutExposingSensitiveDetails() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());

        // Sensitive management endpoints must not be exposed
        mockMvc.perform(get("/actuator/env"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/beans"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/configprops"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void jwtServiceRejectsMissingBlankOrShortSecretsInProduction() {
        assertThatThrownBy(() -> new JwtService(null, 3600000))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");

        assertThatThrownBy(() -> new JwtService("   ", 3600000))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");

        assertThatThrownBy(() -> new JwtService("short-secret-under-32-bytes", 3600000))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    void portConfigurationSupportsRenderPortAndLocalDefault() {
        String configuredPort = environment.getProperty("server.port");
        assertThat(configuredPort).isNotNull();
    }

    @Test
    void sandboxClientFailsClosedWhenSharedSecretMissingOrSandboxUnreachable() {
        SandboxClient unconfigured = new SandboxClient(objectMapper, "http://localhost:9000", "", 5);
        assertThatThrownBy(() -> unconfigured.execute(ProgrammingLanguage.PYTHON, "print(1)", ""))
                .isInstanceOf(SandboxUnavailableException.class)
                .hasMessageContaining("not configured");

        SandboxClient unreachable = new SandboxClient(objectMapper, "http://127.0.0.1:19998", "secret", 2);
        assertThatThrownBy(() -> unreachable.execute(ProgrammingLanguage.PYTHON, "print(1)", ""))
                .isInstanceOf(SandboxUnavailableException.class);
    }
}
