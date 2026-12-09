package com.codequest.ai;

public record AiCompletionResponse(
        boolean success,
        String provider,
        String model,
        String content,
        String errorMessage
) {
    public static AiCompletionResponse ok(String provider, String model, String content) {
        return new AiCompletionResponse(true, provider, model, content, null);
    }

    public static AiCompletionResponse unavailable(String provider, String model, String errorMessage) {
        return new AiCompletionResponse(false, provider, model, null, errorMessage);
    }
}
