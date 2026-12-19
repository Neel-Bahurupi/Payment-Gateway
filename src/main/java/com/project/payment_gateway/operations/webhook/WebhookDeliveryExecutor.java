package com.project.payment_gateway.operations.webhook;

import com.project.payment_gateway.common.enums.WebhookEventStatus;
import com.project.payment_gateway.operations.entity.WebhookEvent;
import com.project.payment_gateway.operations.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class WebhookDeliveryExecutor {

    private static final List<Duration> BACKOFF = List.of(
            Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30),
            Duration.ofHours(1), Duration.ofHours(6), Duration.ofHours(12), Duration.ofDays(1)
    );
    private final WebhookEventRepository webhookEventRepository;
    private final WebhookRetryQueue webhookRetryQueue;
    private final RestClient restClient;
    private final WebhookDlqRecorder webhookDlqRecorder;

    private final int INT_MAX_ATTEMPTS = 7;

    @Value("${webhook.delivery.signature-header:X-Signature}")
    private String signatureHeader;

    public void deliver(UUID webhookEventId) {
        Optional<WebhookEvent> webhookEvent = webhookEventRepository.findById(webhookEventId);

        if (webhookEvent.isEmpty()) {
            log.warn("Webhook event not found for id: {}", webhookEventId);
            return;
        }

        WebhookEvent event = webhookEvent.get();

        if (event.getStatus() == WebhookEventStatus.DELIVERED || event.getStatus() == WebhookEventStatus.DEAD) {
            log.info("Cannot deliver the event with id: {}, status: {}", webhookEventId, event.getStatus());
            return;
        }

        event.setAttempts(event.getAttempts() + 1);
        event.setLastAttemptAt(LocalDateTime.now());

        try {
            var response = restClient.post()
                    .uri(event.getTargetUrl())
                    .header(signatureHeader, event.getSignature())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(
                            Map.of("event", event.getEventType(),
                                    "payload", event.getPayload()
                            )
                    )
                    .retrieve()
                    .toBodilessEntity();

            int statusCode = response.getStatusCode().value();
            event.setLastResponseCode(statusCode);

            if (response.getStatusCode().is2xxSuccessful()) {
                event.setStatus(WebhookEventStatus.DELIVERED);
                event.setDeliveredAt(LocalDateTime.now());
                webhookEventRepository.save(event);
                log.info("Webhook event delivered successfully, id: {}, targetUrl: {}", webhookEventId, event.getTargetUrl());
                return;
            }

            handleAttemptFailure(event, "Non-successful response code: " + statusCode);
        } catch (Exception ex) {
            log.error("Webhook delivery failed for event id: {}, targetUrl: {}, error: {}", webhookEventId, event.getTargetUrl(), ex.getMessage());
            event.setLastResponseBody(ex.getMessage());
            handleAttemptFailure(event, ex.getMessage());
        }

    }

    private void handleAttemptFailure(WebhookEvent event, String message) {
        event.setLastResponseBody(message);
        if (event.getAttempts() >= INT_MAX_ATTEMPTS) {
            log.warn("Webhook event marked as DEAD after {} attempts, id: {}, targetUrl: {}", event.getAttempts(), event.getId(), event.getTargetUrl());
            event.setStatus(WebhookEventStatus.DEAD);
            webhookEventRepository.save(event);
            webhookDlqRecorder.recordAfterAttemptsExhausted(event, message);
            return;
        }

        Duration backoffDuration = BACKOFF.get(Math.min(event.getAttempts() - 1, BACKOFF.size() - 1));
        log.info("Webhook event will be retried after {} minutes, id: {}, targetUrl: {}", backoffDuration.toMinutes(), event.getId(), event.getTargetUrl());

        event.setNextRetryAt(LocalDateTime.now().plus(backoffDuration));
        webhookEventRepository.save(event);
        webhookRetryQueue.enqueue(event.getId().toString(), event.getNextRetryAt());

    }

}
