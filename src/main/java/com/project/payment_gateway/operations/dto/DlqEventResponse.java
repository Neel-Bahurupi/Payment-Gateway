package com.project.payment_gateway.operations.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record DlqEventResponse(
        UUID id,
        UUID merchantId,
        String finalError,
        UUID webhookEventId,
        String eventType,
        String targetUrl,
        boolean replayable,
        LocalDateTime movedAt,
        LocalDateTime replayedAt
) {
}
