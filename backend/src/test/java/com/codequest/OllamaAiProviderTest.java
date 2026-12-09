package com.codequest;

import com.codequest.ai.AiCompletionRequest;
import com.codequest.ai.AiCompletionResponse;
import com.codequest.ai.AiHealthStatus;
import com.codequest.ai.OllamaAiProvider;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class OllamaAiProviderTest {

    @Test
    void handlesUnavailableOllamaGracefullyWithoutThrowing() {
        OllamaAiProvider provider = new OllamaAiProvider("http://localhost:19999", "llama3.2:3b", 1);

        AiHealthStatus health = provider.checkHealth();
        assertThat(health.available()).isFalse();
        assertThat(health.provider()).isEqualTo("ollama");
        assertThat(health.message()).contains("unavailable");

        AiCompletionResponse response = provider.generate(
                new AiCompletionRequest("You are a tutor.", "Explain loops.")
        );
        assertThat(response.success()).isFalse();
        assertThat(response.errorMessage()).contains("AI service unavailable");
    }

    @Test
    void parsesSuccessfulOllamaHealthAndGenerationResponses() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/api/tags", exchange -> {
            byte[] resp = "{\"models\":[]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });
        server.createContext("/api/generate", exchange -> {
            byte[] resp = "{\"response\":\"A loop repeats a block of code.\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });
        server.start();

        try {
            String baseUrl = "http://localhost:" + server.getAddress().getPort();
            OllamaAiProvider provider = new OllamaAiProvider(baseUrl, "llama3.2:3b", 5);

            AiHealthStatus health = provider.checkHealth();
            assertThat(health.available()).isTrue();

            AiCompletionResponse completion = provider.generate(
                    new AiCompletionRequest("Be concise.", "What is a loop?")
            );
            assertThat(completion.success()).isTrue();
            assertThat(completion.content()).isEqualTo("A loop repeats a block of code.");
        } finally {
            server.stop(0);
        }
    }
}
