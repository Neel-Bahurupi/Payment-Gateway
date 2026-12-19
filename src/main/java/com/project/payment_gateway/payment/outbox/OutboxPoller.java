package com.project.payment_gateway.payment.outbox;

import com.project.payment_gateway.common.config.KafkaProperties;
import com.project.payment_gateway.common.enums.OutboxStatus;
import com.project.payment_gateway.payment.entity.OutboxEvent;
import com.project.payment_gateway.payment.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxPoller {

    private static final long SEND_TIMEOUT_SECONDS = 5;

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final KafkaProperties kafkaProperties;
    private final OutboxResulthandler outboxResulthandler;

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void poll() {
        List<OutboxEvent> pendingEvents = outboxEventRepository
                .findByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING);

        if (pendingEvents.isEmpty()) return;

        List<CompletableFuture<SendResult<String, Object>>> inFlight = new ArrayList<>(pendingEvents.size());
        for (OutboxEvent event : pendingEvents) {
            try {
                String topic = kafkaProperties.topicFor(event.getAggregateType());
                String key = extractMerchantId(event.getPayload());

                Map<String, Object> envelope = Map.of(
                        "eventType", event.getEventType(),
                        "aggregateType", event.getAggregateType().toString(),
                        "aggregateId", event.getAggregateId().toString(),
                        "data", event.getPayload()
                );

                inFlight.add(kafkaTemplate.send(topic, key, envelope));
            } catch (Exception e) {
                inFlight.add(CompletableFuture.failedFuture(e));
            }
        }

        for (int i = 0; i < pendingEvents.size(); i++) {
            OutboxEvent event = pendingEvents.get(i);
            try {
                inFlight.get(i).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                outboxResulthandler.handleEventPublished(event);
            } catch (Exception e) {
                log.error("Outbox event failed, eventId: {}, attempts: {}", event.getId(), event.getAttempts(), e);
                outboxResulthandler.handleEventFailed(event, e.getMessage() != null ? e.getMessage() : e.toString());
            }
        }
    }

    private String extractMerchantId(Map<String, Object> payload) {
        Object value = payload.get("merchantId");
        return value != null ? value.toString() : "unknown";
    }
}
