package com.project.payment_gateway.vault.dto.response;

import com.project.payment_gateway.common.enums.CardBrand;

public record TokenizeResponse(
        String token,
        String lastFour,
        CardBrand brand,
        Integer expiryMonth,
        Integer expiryYear
) {
}
