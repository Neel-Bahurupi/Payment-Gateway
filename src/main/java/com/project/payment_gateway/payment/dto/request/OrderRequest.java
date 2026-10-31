package com.project.payment_gateway.payment.dto.request;

import com.project.payment_gateway.common.entity.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.Map;

public record OrderRequest(
        @NotNull(message = "Amount is required")
        @Valid
        Money amount,

        @Size(max=100)
        String receipt,

        Map<String, Object> notes,

        LocalDateTime expiresAt
) {
}
