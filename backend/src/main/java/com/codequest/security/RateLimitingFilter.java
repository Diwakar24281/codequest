package com.codequest.security;

import com.codequest.exception.ApiError;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Lightweight in-memory Bucket4j rate limiter for single-instance deployment.
 * Protects authentication endpoints (and future AI/code-execution endpoints)
 * without requiring Redis or external infrastructure.
 */
@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    private final boolean enabled;
    private final int authRequestsPerMinute;
    private final int apiRequestsPerMinute;
    private final ObjectMapper objectMapper;

    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterAccess(15, TimeUnit.MINUTES)
            .build();

    public RateLimitingFilter(
            ObjectMapper objectMapper,
            @Value("${codequest.rate-limit.enabled:true}") boolean enabled,
            @Value("${codequest.rate-limit.auth-requests-per-minute:20}") int authRequestsPerMinute,
            @Value("${codequest.rate-limit.api-requests-per-minute:120}") int apiRequestsPerMinute) {
        this.objectMapper = objectMapper;
        this.enabled = enabled;
        this.authRequestsPerMinute = Math.max(1, authRequestsPerMinute);
        this.apiRequestsPerMinute = Math.max(1, apiRequestsPerMinute);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        if (!enabled || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI();
        if (path.startsWith("/api/health") || path.startsWith("/actuator")) {
            filterChain.doFilter(request, response);
            return;
        }

        boolean isAuthEndpoint = path.equals("/api/auth/login") || path.equals("/api/auth/register");
        boolean isHighCostEndpoint = path.startsWith("/api/jobs")
                || path.startsWith("/api/ai")
                || path.startsWith("/api/playground");

        String tier = (isAuthEndpoint || isHighCostEndpoint) ? "strict" : "api";
        int limit = tier.equals("strict") ? authRequestsPerMinute : apiRequestsPerMinute;
        String key = tier + ":" + resolveClientIp(request);

        Bucket bucket = buckets.get(key, k -> Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(limit)
                        .refillGreedy(limit, Duration.ofMinutes(1))
                        .build())
                .build());

        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            response.setHeader("X-Rate-Limit-Remaining", String.valueOf(probe.getRemainingTokens()));
            filterChain.doFilter(request, response);
            return;
        }

        long waitSeconds = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()) + 1);
        response.setStatus(429);
        response.setHeader("Retry-After", String.valueOf(waitSeconds));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiError error = ApiError.of(
                429,
                "Too Many Requests",
                "Rate limit exceeded. Please try again in " + waitSeconds + " seconds.",
                path
        );
        objectMapper.writeValue(response.getOutputStream(), error);
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }
}
