package com.codequest.service;

import com.codequest.entity.ProgrammingLanguage;
import com.codequest.entity.SubmissionStatus;
import com.codequest.exception.SandboxSaturatedException;
import com.codequest.exception.SandboxUnavailableException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

@Service
public class SandboxClient {

    public record SandboxExecutionResult(
            SubmissionStatus status,
            String stdout,
            String stderr,
            String compileError,
            int executionMs
    ) {}

    private final ObjectMapper objectMapper;
    private final String sandboxUrl;
    private final String sharedSecret;
    private final int timeoutSeconds;
    private final HttpClient httpClient;

    public SandboxClient(
            ObjectMapper objectMapper,
            @Value("${codequest.sandbox.url:http://localhost:9000}") String sandboxUrl,
            @Value("${codequest.sandbox.shared-secret:}") String sharedSecret,
            @Value("${codequest.sandbox.timeout-seconds:15}") int timeoutSeconds) {
        this.objectMapper = objectMapper;
        this.sandboxUrl = sandboxUrl.endsWith("/") ? sandboxUrl.substring(0, sandboxUrl.length() - 1) : sandboxUrl;
        this.sharedSecret = sharedSecret == null ? "" : sharedSecret;
        this.timeoutSeconds = Math.max(2, timeoutSeconds);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }

    public SandboxExecutionResult execute(ProgrammingLanguage language, String sourceCode, String stdin) {
        if (sharedSecret.isBlank()) {
            throw new SandboxUnavailableException("Isolated code sandbox is not configured.");
        }

        try {
            String requestJson = objectMapper.writeValueAsString(Map.of(
                    "language", language.name(),
                    "sourceCode", sourceCode,
                    "stdin", stdin == null ? "" : stdin
            ));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(sandboxUrl + "/execute"))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json")
                    .header("X-Sandbox-Token", sharedSecret)
                    .POST(HttpRequest.BodyPublishers.ofString(requestJson))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();

            if (status == 429) {
                throw new SandboxSaturatedException("Code sandbox is busy. Please retry shortly.");
            }
            if (status == 400) {
                throw new IllegalArgumentException("Invalid code execution request.");
            }
            if (status == 401 || status == 403 || status >= 500) {
                throw new SandboxUnavailableException("Isolated code execution is currently unavailable.");
            }
            if (status != 200) {
                throw new SandboxUnavailableException("Unexpected response from code sandbox.");
            }

            JsonNode root = objectMapper.readTree(response.body());
            SubmissionStatus parsedStatus = SubmissionStatus.valueOf(root.path("status").asText("SANDBOX_UNAVAILABLE"));
            String stdout = root.path("stdout").asText("");
            String stderr = root.path("stderr").asText("");
            String compileError = root.path("compileError").isNull() ? null : root.path("compileError").asText(null);
            int executionMs = root.path("executionMs").asInt(0);

            if (parsedStatus == SubmissionStatus.SANDBOX_UNAVAILABLE) {
                throw new SandboxUnavailableException("Isolated code execution is currently unavailable.");
            }

            return new SandboxExecutionResult(parsedStatus, stdout, stderr, compileError, executionMs);
        } catch (SandboxUnavailableException | SandboxSaturatedException | IllegalArgumentException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new SandboxUnavailableException("Code sandbox execution was interrupted.", ex);
        } catch (IOException ex) {
            throw new SandboxUnavailableException("Code sandbox is unreachable.", ex);
        }
    }
}
