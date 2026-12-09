package com.codequest.ai;

public interface AiProvider {
    String getProviderName();
    AiHealthStatus checkHealth();
    AiCompletionResponse generate(AiCompletionRequest request);
}
