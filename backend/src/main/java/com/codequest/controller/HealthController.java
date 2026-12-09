package com.codequest.controller;

import com.codequest.ai.AiHealthStatus;
import com.codequest.ai.AiProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/health")
public class HealthController {

    private final JdbcTemplate jdbcTemplate;
    private final AiProvider aiProvider;

    public HealthController(JdbcTemplate jdbcTemplate, AiProvider aiProvider) {
        this.jdbcTemplate = jdbcTemplate;
        this.aiProvider = aiProvider;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> health() {
        boolean dbUp = checkDatabase();
        AiHealthStatus aiStatus = aiProvider.checkHealth();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", dbUp ? "UP" : "DEGRADED");
        body.put("timestamp", Instant.now().toString());
        body.put("database", Map.of("status", dbUp ? "UP" : "DOWN"));
        body.put("ai", aiStatus);
        return ResponseEntity.ok(body);
    }

    @GetMapping("/ai")
    public ResponseEntity<AiHealthStatus> aiHealth() {
        return ResponseEntity.ok(aiProvider.checkHealth());
    }

    private boolean checkDatabase() {
        try {
            Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return result != null && result == 1;
        } catch (Exception ex) {
            return false;
        }
    }
}
