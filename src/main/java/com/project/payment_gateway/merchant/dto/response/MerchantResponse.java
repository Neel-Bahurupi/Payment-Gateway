package com.project.payment_gateway.merchant.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.project.payment_gateway.common.enums.BusinessType;
import com.project.payment_gateway.common.enums.MerchantStatus;

import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record MerchantResponse(
        UUID id,
        String name,
        String email,
        String businessName,
        BusinessType businessType,
        MerchantStatus merchantStatus,
        String websiteUrl,
        String contactNumber,
        String gstId,
        String panId,
        String settlementBankAccount,
        String settlementBankIfsc,
        String settlementBankAccountHolderName
) {
}
