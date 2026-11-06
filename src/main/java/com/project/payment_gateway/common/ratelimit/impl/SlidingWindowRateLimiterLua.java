package com.project.payment_gateway.common.ratelimit.impl;

import com.project.payment_gateway.common.ratelimit.RateLimitResult;
import com.project.payment_gateway.common.ratelimit.RateLimiter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Sliding window rate limiter backed by a single Lua script.
 * <p>
 * Redis runs the script single-threaded from start to finish, so the whole
 * cleanup -> count -> admit sequence is atomic. That removes the race the
 * multi-round-trip implementation has, where concurrent requests (in different
 * threads or different instances) can all read the same count and all get
 * admitted past the limit.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.rate-limit.method", havingValue = "sliding-lua")
public class SlidingWindowRateLimiterLua implements RateLimiter {

    private static final String KEY_PREFIX = "ratelimit:sliding:";

    private static final RedisScript<List<Long>> SLIDING_WINDOW_SCRIPT = loadScript();

    private final StringRedisTemplate redisTemplate;

    private static RedisScript<List<Long>> loadScript() {
        DefaultRedisScript<List<Long>> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("scripts/sliding_window_rate_limit.lua"));
        script.setResultType((Class) List.class);
        return script;
    }

    @Override
    public RateLimitResult check(String key, int maxRequestAllowed, long windowSeconds) {

        String redisKey = KEY_PREFIX + key;
        long nowMs = System.currentTimeMillis();

        try {
            List<Long> result = redisTemplate.execute(
                    SLIDING_WINDOW_SCRIPT,
                    List.of(redisKey),
                    String.valueOf(nowMs),
                    String.valueOf(windowSeconds * 1000),
                    String.valueOf(maxRequestAllowed),
                    nowMs + "-" + UUID.randomUUID()
            );

            if (result == null || result.size() < 3) {
                log.warn("Unexpected rate limiter script result for key {}: {}", key, result);
                return RateLimitResult.allowed(maxRequestAllowed); // fail open
            }

            return result.get(0) == 1L
                    ? RateLimitResult.allowed(result.get(1).intValue())
                    : RateLimitResult.denied(result.get(2).intValue());

        } catch (Exception e) {
            log.warn("Rate limiter unavailable, failing open for key {}", key, e);
            return RateLimitResult.allowed(maxRequestAllowed);
        }
    }
}
