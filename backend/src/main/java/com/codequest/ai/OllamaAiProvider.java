package com.codequest.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;

@Component
@ConditionalOnProperty(name = "codequest.ai.provider", havingValue = "ollama", matchIfMissing = true)
public class OllamaAiProvider implements AiProvider {

    private final RestClient restClient;
    private final String baseUrl;
    private final String model;

    public OllamaAiProvider(
            @Value("${codequest.ai.ollama.base-url:http://localhost:11434}") String baseUrl,
            @Value("${codequest.ai.ollama.model:llama3.2:3b}") String model,
            @Value("${codequest.ai.ollama.timeout-seconds:30}") int timeoutSeconds) {
        this.baseUrl = baseUrl;
        this.model = model;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(Math.min(timeoutSeconds, 5)));
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }

    @Override
    public String getProviderName() {
        return "ollama";
    }

    @Override
    public AiHealthStatus checkHealth() {
        try {
            restClient.get()
                    .uri("/api/tags")
                    .retrieve()
                    .toBodilessEntity();
            return new AiHealthStatus(true, "ollama", model, "Ollama is reachable at " + baseUrl);
        } catch (Exception ex) {
            return new AiHealthStatus(
                    false,
                    "ollama",
                    model,
                    "Ollama is currently unavailable at " + baseUrl + " (" + ex.getClass().getSimpleName() + ")"
            );
        }
    }

    @Override
    public AiCompletionResponse generate(AiCompletionRequest request) {
        try {
            String prompt = (request.systemPrompt() != null && !request.systemPrompt().isBlank())
                    ? request.systemPrompt() + "\n\n" + request.userPrompt()
                    : request.userPrompt();

            Map<?, ?> body = restClient.post()
                    .uri("/api/generate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "model", model,
                            "prompt", prompt,
                            "stream", false
                    ))
                    .retrieve()
                    .body(Map.class);

            Object responseText = body != null ? body.get("response") : null;
            if (responseText == null) {
                return AiCompletionResponse.unavailable("ollama", model, "Empty response from Ollama");
            }
            return AiCompletionResponse.ok("ollama", model, responseText.toString());
        } catch (Exception ex) {
            return AiCompletionResponse.unavailable(
                    "ollama",
                    model,
                    "AI service unavailable: " + ex.getMessage()
            );
        }
    }
}
