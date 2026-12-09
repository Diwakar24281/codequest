package com.codequest.ai;

public record AiHealthStatus(
        boolean available,
        String provider,
        String model,
        String message
) {}
