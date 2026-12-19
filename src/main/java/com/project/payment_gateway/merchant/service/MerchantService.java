package com.project.payment_gateway.merchant.service;

import com.project.payment_gateway.merchant.dto.request.UpdateMerchantProfileRequest;
import com.project.payment_gateway.merchant.dto.response.MerchantResponse;

import java.util.UUID;

public interface MerchantService {

    MerchantResponse getProfile(UUID merchantId);

    MerchantResponse updateProfile(UUID merchantId, UpdateMerchantProfileRequest request);

    MerchantResponse submitKyc(UUID merchantId);
}
