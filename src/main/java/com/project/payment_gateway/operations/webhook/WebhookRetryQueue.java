package com.project.payment_gateway.operations.webhook;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class WebhookRetryQueue {

    // range + remove in one script, so two schedulers can't both claim the same event
    private static final RedisScript<List> POLL_DUE = RedisScript.of("""
            local due = redis.call('ZRANGEBYSCORE', KEYS[1], 0, ARGV[1], 'LIMIT', 0, tonumber(ARGV[2]))
            if #due > 0 then redis.call('ZREM', KEYS[1], unpack(due)) end
            return due
            """, List.class);

    private final StringRedisTemplate redisTemplate;

    @Value("${app.webhook.delivery.redis-key}")
    private String key;

    private static long getEpochMilli(LocalDateTime nextRetryAt) {
        return nextRetryAt.toInstant(ZoneOffset.UTC).toEpochMilli();
    }

    public void enqueue(String webhookEventId, LocalDateTime nextRetryAt) {
        redisTemplate.opsForZSet().add(key, webhookEventId, getEpochMilli(nextRetryAt));
    }

    public void enqueueIfAbsent(String webhookEventId, LocalDateTime nextRetryAt) {
        redisTemplate.opsForZSet().addIfAbsent(key, webhookEventId, getEpochMilli(nextRetryAt));
    }

    public Set<UUID> pollDue(int limit) {
        long now = getEpochMilli(LocalDateTime.now());

        List<?> due = redisTemplate.execute(POLL_DUE, List.of(key), String.valueOf(now), String.valueOf(limit));

        Set<UUID> ids = new HashSet<>();
        if (due != null) {
            for (Object id : due) {
                ids.add(UUID.fromString(id.toString()));
            }
        }
        return ids;
    }
}
