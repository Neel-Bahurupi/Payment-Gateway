package com.project.payment_gateway.common.idempotency.impl;

import com.project.payment_gateway.common.exception.IdempotencyStoreUnavailableException;
import com.project.payment_gateway.common.idempotency.IdempotencyStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

@Component
@Slf4j
@RequiredArgsConstructor
public class RedisIdempotencyStore implements IdempotencyStore {

    private static final String PREFIX = "idempotency:";
    private final StringRedisTemplate redisTemplate;

    @Override
    public boolean setIfAbsent(String key, Duration ttl) {
        try {
            Boolean set = redisTemplate.opsForValue().setIfAbsent(PREFIX + key, IN_PROGRESS, ttl);
            return Boolean.TRUE.equals(set);
        } catch (DataAccessException ex) {
            // cannot guarantee the claim, and failing open here risks double-processing
            // a payment, so surface the outage instead of silently letting the request through
            throw new IdempotencyStoreUnavailableException("Idempotency store unavailable", ex);
        }
    }

    @Override
    public void store(String key, String value, Duration ttl) {
        try {
            redisTemplate.opsForValue().set(PREFIX + key, value, ttl);
        } catch (DataAccessException ex) {
            log.warn("Failed to persist, failing open for key: {}", key, ex);
        }
    }

    @Override
    public Optional<String> get(String key) {
        try {
            return Optional.ofNullable(redisTemplate.opsForValue().get(PREFIX + key));
        } catch (DataAccessException ex) {
            log.warn("Failed to persist, failing open for key: {}", key, ex);
            return Optional.empty();
        }
    }

    @Override
    public void delete(String key) {
        try {
            redisTemplate.delete(PREFIX + key);
        } catch (DataAccessException ex) {
            log.warn("Failed to clear idempotency key: {}", key, ex);
        }
    }
}
