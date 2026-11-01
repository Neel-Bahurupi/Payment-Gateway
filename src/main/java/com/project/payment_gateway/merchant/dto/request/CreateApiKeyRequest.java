package com.project.payment_gateway.merchant.dto.request;

import com.project.payment_gateway.common.enums.Environment;
import jakarta.validation.constraints.NotNull;

public record CreateApiKeyRequest(
        @NotNull(message = "Environment is required") Environment environment
) {
}
