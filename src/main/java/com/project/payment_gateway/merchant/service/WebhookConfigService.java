package com.project.payment_gateway.merchant.service;

import com.project.payment_gateway.merchant.dto.request.UpdateWebhookConfigRequest;
import com.project.payment_gateway.merchant.dto.response.WebhookConfigResponse;

import java.util.UUID;

public interface WebhookConfigService {

    WebhookConfigResponse create(UUID merchantId, UpdateWebhookConfigRequest request);

}
