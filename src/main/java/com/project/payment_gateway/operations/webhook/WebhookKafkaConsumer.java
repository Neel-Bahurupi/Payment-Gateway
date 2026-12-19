package com.project.payment_gateway.operations.webhook;

import com.project.payment_gateway.common.dto.WebhookTarget;
import com.project.payment_gateway.common.enums.WebhookEventStatus;
import com.project.payment_gateway.common.util.SignerUtil;
import com.project.payment_gateway.merchant.api.MerchantLookupService;
import com.project.payment_gateway.operations.entity.WebhookEvent;
import com.project.payment_gateway.operations.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.dao.DataAccessException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.CannotCreateTransactionException;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class WebhookKafkaConsumer {

    private final MerchantLookupService merchantLookupService;
    private final ObjectMapper objectMapper;
    private final SignerUtil signerUtil;
    private final WebhookEventRepository webhookEventRepository;
    private final WebhookDlqRecorder webhookDlqRecorder;
    private final WebhookRetryQueue retryQueue;

    @KafkaListener(topics = {
            "${app.kafka.topics.payment}",
            "${app.kafka.topics.order}",
            "${app.kafka.topics.refund}",
            "${app.kafka.topics.settlement}"
    })
    public void onWebhookEvent(ConsumerRecord<String, Map<String, Object>> record, Acknowledgment ack) {
        try {
            Map<String, Object> envelope = record.value();
            Map<String, Object> data = (Map<String, Object>) envelope.get("data");
            String eventType = (String) envelope.get("eventType");

            Object rawMerchantId = data.get("merchantId");
            if (rawMerchantId == null) {
                log.warn("No merchant id was found and skipping the event: {}", eventType);
                ack.acknowledge();
                return;
            }

            UUID merchantId = UUID.fromString(rawMerchantId.toString());

            List<WebhookTarget> targets = merchantLookupService.getActiveConfigForEvent(merchantId, eventType);

            if (targets.isEmpty()) {
                log.info("No active webhook config found for merchantId: {}, eventType: {}", merchantId, eventType);
                ack.acknowledge();
                return;
            }

            Map<String, Object> signatureData = Map.of(
                    "event", eventType,
                    "payload", data
            );
            String signatureJson = objectMapper.writeValueAsString(signatureData);

            for (WebhookTarget target : targets) {
                String signature = signerUtil.sign(signatureJson, target.webhookSecret());

                WebhookEvent webhookEvent = WebhookEvent.builder()
                        .merchantId(merchantId)
                        .targetUrl(target.targetUrl())
                        .eventType(eventType)
                        .payload(data)
                        .signature(signature)
                        .status(WebhookEventStatus.PENDING)
                        .nextRetryAt(LocalDateTime.now())
                        .build();

                webhookEvent = webhookEventRepository.save(webhookEvent);

                retryQueue.enqueue(webhookEvent.getId().toString(), webhookEvent.getNextRetryAt());
            }
            ack.acknowledge();
        } catch (DataAccessException | CannotCreateTransactionException ex) {
            log.error("Database error while processing webhook event, offset: {}, partition: {}, topic: {}, error: {}",
                    record.offset(), record.partition(), record.topic(), ex.getMessage());
        } catch (Exception ex) {
            log.error("Webhook consumer failed to process the record, offset: {}, partition: {}, topic: {}, error: {}",
                    record.offset(), record.partition(), record.topic(), ex.getMessage());

            webhookDlqRecorder.recordConsumerFailed(record, ex.getMessage());
            ack.acknowledge();
        }

    }
}
