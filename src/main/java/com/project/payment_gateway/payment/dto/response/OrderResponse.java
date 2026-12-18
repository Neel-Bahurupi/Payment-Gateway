package com.project.payment_gateway.payment.dto.response;

import com.project.payment_gateway.common.entity.Money;
import com.project.payment_gateway.common.enums.OrderStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public record OrderResponse(
        UUID id,
        UUID merchantId,
        UUID customerId,
        String receipt,
        Money amount,
        OrderStatus status,
        Integer attempts,
        LocalDateTime expiresAt,
        LocalDateTime createdAt
) {
}
