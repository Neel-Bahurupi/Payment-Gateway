package com.project.payment_gateway.operations.webhook;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class WebhookRetryQueue {

    private final StringRedisTemplate redisTemplate;

    @Value("${app.webhook.delivery.redis-key}")
    private String key;

    private static long getEpochMilli(LocalDateTime nextRetryAt) {
        return nextRetryAt.toInstant(ZoneOffset.UTC).toEpochMilli();
    }

    public void enqueue(String webhookEventId, LocalDateTime nextRetryAt) {
        Long time = getEpochMilli(nextRetryAt);
        redisTemplate.opsForZSet().add(key, webhookEventId, time);
    }

    public Set<UUID> pollDue(int limit) {
        long now = getEpochMilli(LocalDateTime.now());
        Set<ZSetOperations.TypedTuple<String>> due = redisTemplate
                .opsForZSet().rangeByScoreWithScores(key, 0, now, 0, limit);
        if (due == null || due.isEmpty()) return Set.of();

        due.forEach(tuple -> redisTemplate.opsForZSet().remove(key, tuple.getValue()));

        return due.stream()
                .map(tuple -> UUID.fromString(tuple.getValue()))
                .collect(Collectors.toSet());
    }

    public void enqueueIfAbsent(String webhookEventId, LocalDateTime nextRetryAt) {
        redisTemplate.opsForZSet().addIfAbsent(key, webhookEventId, getEpochMilli(nextRetryAt));
    }
}
