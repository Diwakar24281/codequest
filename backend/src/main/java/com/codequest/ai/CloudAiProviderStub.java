package com.codequest.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Provider-independent placeholder for future free-tier cloud AI providers
 * (e.g., Gemini Free Tier, Groq, Hugging Face) without requiring API keys now.
 */
@Component
@ConditionalOnProperty(name = "codequest.ai.provider", havingValue = "cloud")
public class CloudAiProviderStub implements AiProvider {

    private final String baseUrl;
    private final String apiKey;
    private final String model;

    public CloudAiProviderStub(
            @Value("${codequest.ai.cloud.base-url:}") String baseUrl,
            @Value("${codequest.ai.cloud.api-key:}") String apiKey,
            @Value("${codequest.ai.cloud.model:}") String model) {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.model = model;
    }

    @Override
    public String getProviderName() {
        return "cloud";
    }

    @Override
    public AiHealthStatus checkHealth() {
        if (apiKey == null || apiKey.isBlank() || baseUrl == null || baseUrl.isBlank()) {
            return new AiHealthStatus(
                    false,
                    "cloud",
                    model,
                    "Cloud AI provider is selected, but AI_CLOUD_BASE_URL / AI_CLOUD_API_KEY are not configured."
            );
        }
        return new AiHealthStatus(true, "cloud", model, "Cloud AI provider configured for " + baseUrl);
    }

    @Override
    public AiCompletionResponse generate(AiCompletionRequest request) {
        return AiCompletionResponse.unavailable(
                "cloud",
                model,
                "Cloud AI adapter execution will be enabled in Milestone 4."
        );
    }
}
