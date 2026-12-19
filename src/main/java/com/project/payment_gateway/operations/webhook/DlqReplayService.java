package com.project.payment_gateway.operations.webhook;

import com.project.payment_gateway.common.enums.WebhookEventStatus;
import com.project.payment_gateway.common.exception.BusinessRuleViolationException;
import com.project.payment_gateway.common.exception.ResourceNotFoundException;
import com.project.payment_gateway.operations.dto.DlqEventResponse;
import com.project.payment_gateway.operations.entity.DlqEvent;
import com.project.payment_gateway.operations.entity.WebhookEvent;
import com.project.payment_gateway.operations.repository.DlqEventRepository;
import com.project.payment_gateway.operations.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class DlqReplayService {

    private final DlqEventRepository dlqEventRepository;
    private final WebhookEventRepository webhookEventRepository;
    private final WebhookRetryQueue webhookRetryQueue;

    @Transactional(readOnly = true)
    public List<DlqEventResponse> listForMerchant(UUID merchantId) {
        return dlqEventRepository.findByMerchantIdOrderByMovedAtDesc(merchantId).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Puts a dead webhook event back at the front of the delivery queue with a fresh attempt
     * budget. Only events that reached the DLQ through delivery can be replayed; a record that
     * came from an unprocessable Kafka message has no webhook event to redeliver.
     */
    @Transactional
    public DlqEventResponse replay(UUID merchantId, UUID dlqEventId) {
        DlqEvent dlqEvent = dlqEventRepository.findByIdAndMerchantId(dlqEventId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("dlq_event", dlqEventId));

        WebhookEvent webhookEvent = dlqEvent.getWebhookEvent();
        if (webhookEvent == null) {
            throw new BusinessRuleViolationException("DLQ_NOT_REPLAYABLE",
                    "This record came from a message the consumer could not process; there is no webhook event to redeliver");
        }

        LocalDateTime now = LocalDateTime.now();
        webhookEvent.setStatus(WebhookEventStatus.PENDING);
        webhookEvent.setAttempts(0);
        webhookEvent.setNextRetryAt(now);
        webhookEvent.setLastResponseCode(null);
        webhookEvent.setLastResponseBody(null);
        webhookEventRepository.save(webhookEvent);

        dlqEvent.setReplayedAt(now);
        dlqEventRepository.save(dlqEvent);

        webhookRetryQueue.enqueue(webhookEvent.getId().toString(), now);

        log.info("DLQ event {} replayed: webhook event {} re-queued for {}", dlqEventId, webhookEvent.getId(), webhookEvent.getTargetUrl());
        return toResponse(dlqEvent);
    }

    private DlqEventResponse toResponse(DlqEvent dlq) {
        WebhookEvent event = dlq.getWebhookEvent();
        return new DlqEventResponse(
                dlq.getId(),
                dlq.getMerchantId(),
                dlq.getFinalError(),
                event != null ? event.getId() : null,
                event != null ? event.getEventType() : null,
                event != null ? event.getTargetUrl() : null,
                event != null,
                dlq.getMovedAt(),
                dlq.getReplayedAt()
        );
    }
}
