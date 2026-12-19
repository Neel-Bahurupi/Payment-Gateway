package com.project.payment_gateway.merchant.api;

import com.project.payment_gateway.common.dto.WebhookTarget;

import java.util.List;
import java.util.UUID;

public interface MerchantWebhookApi {

    List<WebhookTarget> getActiveConfigForEvent(UUID merchantId, String eventType);
}
