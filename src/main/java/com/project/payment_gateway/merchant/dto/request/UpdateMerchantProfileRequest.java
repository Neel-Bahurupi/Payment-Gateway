package com.project.payment_gateway.merchant.dto.request;

import com.project.payment_gateway.common.enums.BusinessType;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Every field is optional; only the ones present are applied. KYC submission checks that the
 * ones it needs have been set.
 */
public record UpdateMerchantProfileRequest(
        @Size(max = 100) String businessName,
        BusinessType businessType,
        @Size(max = 200) @Pattern(regexp = "^https?://.+", message = "Website must be an http(s) URL") String websiteUrl,
        @Size(max = 20) String contactNumber,
        @Size(max = 20) String gstId,
        @Pattern(regexp = "^[A-Z]{5}[0-9]{4}[A-Z]$", message = "PAN must look like ABCDE1234F") String panId,
        @Pattern(regexp = "^[0-9]{9,18}$", message = "Bank account must be 9 to 18 digits") String settlementBankAccount,
        @Pattern(regexp = "^[A-Z]{4}0[A-Z0-9]{6}$", message = "IFSC must look like HDFC0001234") String settlementBankIfsc,
        @Size(max = 100) String settlementBankAccountHolderName
) {
}
