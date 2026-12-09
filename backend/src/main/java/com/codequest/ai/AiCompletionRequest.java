package com.codequest.ai;

public record AiCompletionRequest(
        String systemPrompt,
        String userPrompt
) {}
