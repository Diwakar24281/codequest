package com.codequest.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * In-memory Caffeine caching for read-heavy public/shared learning data only.
 * Private user profiles, auth responses, and per-user progress are never cached here.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    public static final String COURSES_CACHE = "courses";
    public static final String COURSE_DETAIL_CACHE = "courseDetail";
    public static final String LESSONS_CACHE = "lessons";
    public static final String ASSESSMENTS_CACHE = "assessments";
    public static final String LEADERBOARD_CACHE = "leaderboard";

    @Bean
    public CacheManager cacheManager() {
        SimpleCacheManager manager = new SimpleCacheManager();
        manager.setCaches(List.of(
                buildCache(COURSES_CACHE, 200, 10, TimeUnit.MINUTES),
                buildCache(COURSE_DETAIL_CACHE, 200, 10, TimeUnit.MINUTES),
                buildCache(LESSONS_CACHE, 500, 10, TimeUnit.MINUTES),
                buildCache(ASSESSMENTS_CACHE, 500, 10, TimeUnit.MINUTES),
                buildCache(LEADERBOARD_CACHE, 20, 2, TimeUnit.MINUTES)
        ));
        return manager;
    }

    private CaffeineCache buildCache(String name, int maxSize, long duration, TimeUnit unit) {
        return new CaffeineCache(name, Caffeine.newBuilder()
                .maximumSize(maxSize)
                .expireAfterWrite(duration, unit)
                .recordStats()
                .build());
    }
}
