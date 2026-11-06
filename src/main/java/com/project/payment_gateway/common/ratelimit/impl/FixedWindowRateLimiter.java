package com.project.payment_gateway.common.ratelimit.impl;

import com.project.payment_gateway.common.ratelimit.RateLimitResult;
import com.project.payment_gateway.common.ratelimit.RateLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.rate-limit.method", havingValue = "fixed")
public class FixedWindowRateLimiter implements RateLimiter {

    private final StringRedisTemplate redisTemplate;

    @Override
    public RateLimitResult check(String key, int maxRequestAllowed, long windowSeconds) {

        String redisKey = "ratelimit:fixed:" + key;

        Long count = redisTemplate.opsForValue().increment(redisKey);

        if (count == null) return RateLimitResult.allowed(maxRequestAllowed); // Case when redis server is down

        if (count == 1) {
            redisTemplate.expire(redisKey, Duration.ofSeconds(windowSeconds));
        }

        if (count > maxRequestAllowed) {
            Long ttl = redisTemplate.getExpire(redisKey, TimeUnit.SECONDS);
            if (ttl != null && ttl == -1) {
                redisTemplate.expire(redisKey, Duration.ofSeconds(windowSeconds));
            }
            int retryAfter = (ttl != null && ttl > 0) ? ttl.intValue() : (int) (windowSeconds);
            return RateLimitResult.denied(retryAfter);
        }

        return RateLimitResult.allowed((int) (maxRequestAllowed - count));
    }
}
