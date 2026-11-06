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

/**
 * Token bucket rate limiter backed by a single Lua script.
 * <p>
 * The bucket holds {@code maxRequestAllowed} tokens and refills at
 * {@code maxRequestAllowed / windowSeconds} tokens per second, so the long run
 * rate matches the sliding window but a caller that has been idle may spend the
 * whole bucket at once. Refill is lazy: each call credits the time elapsed since
 * the previous one, so there is no background job.
 * <p>
 * Redis runs the script single-threaded from start to finish, so read, refill
 * and spend are atomic across threads and across gateway instances.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.rate-limit.method", havingValue = "token-bucket")
public class TokenBucketRateLimiter implements RateLimiter {

    private static final String KEY_PREFIX = "ratelimit:bucket:";

    private static final RedisScript<List<Long>> TOKEN_BUCKET_SCRIPT = loadScript();

    private final StringRedisTemplate redisTemplate;

    private static RedisScript<List<Long>> loadScript() {
        DefaultRedisScript<List<Long>> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("scripts/token_bucket_rate_limit.lua"));
        script.setResultType((Class) List.class);
        return script;
    }

    @Override
    public RateLimitResult check(String key, int maxRequestAllowed, long windowSeconds) {

        String redisKey = KEY_PREFIX + key;
        long nowMs = System.currentTimeMillis();

        try {
            List<Long> result = redisTemplate.execute(
                    TOKEN_BUCKET_SCRIPT,
                    List.of(redisKey),
                    String.valueOf(nowMs),
                    String.valueOf(windowSeconds * 1000),
                    String.valueOf(maxRequestAllowed)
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
