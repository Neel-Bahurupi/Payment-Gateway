package com.project.payment_gateway.operations.webhook;

import com.project.payment_gateway.common.enums.WebhookEventStatus;
import com.project.payment_gateway.operations.entity.DlqEvent;
import com.project.payment_gateway.operations.entity.WebhookEvent;
import com.project.payment_gateway.operations.repository.DlqEventRepository;
import com.project.payment_gateway.operations.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class WebhookDlqRecorder {

    private final WebhookEventRepository webhookEventRepository;
    private final DlqEventRepository dlqEventRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAfterAttemptsExhausted(WebhookEvent webhookEvent, String finalError) {
        webhookEvent.setStatus(WebhookEventStatus.DEAD);
        webhookEventRepository.save(webhookEvent);

        DlqEvent dlqEvent = DlqEvent.builder()
                .webhookEvent(webhookEvent)
                .merchantId(webhookEvent.getMerchantId())
                .finalError(finalError)
                .payload(webhookEvent.getPayload())
                .movedAt(LocalDateTime.now())
                .build();
        dlqEventRepository.save(dlqEvent);
        log.info("Webhook event moved to DLQ, eventId: {}, merchantId: {}, error: {}",
                webhookEvent.getId(), webhookEvent.getMerchantId(), finalError);
    }

    public void recordConsumerFailed(ConsumerRecord<String, Map<String, Object>> record, String message) {
        Map<String, Object> envelope = record.value();

        UUID merchantId = null;

        try {
            Map<String, Object> data = (Map<String, Object>) envelope.get("data");
            Object rawMerchantId = data.get("merchantId");
            if (rawMerchantId != null) {
                merchantId = UUID.fromString(rawMerchantId.toString());
            }
        } catch (Exception e) {
            log.error("Failed to extract merchantId from record: {}, error: {}", record, e.getMessage());
        }

        DlqEvent dlqEvent = DlqEvent.builder()
                .webhookEvent(null)
                .merchantId(merchantId)
                .finalError(message)
                .payload(envelope != null ? envelope : Map.of())
                .movedAt(LocalDateTime.now())
                .build();
        dlqEventRepository.save(dlqEvent);
        log.info("Webhook consumer failed, record moved to DLQ, merchantId: {}, error: {}", merchantId, message);
    }
}
