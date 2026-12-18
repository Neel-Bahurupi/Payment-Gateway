package com.project.payment_gateway.merchant.controller;

import com.project.payment_gateway.merchant.dto.request.UpdateWebhookConfigRequest;
import com.project.payment_gateway.merchant.dto.response.WebhookConfigResponse;
import com.project.payment_gateway.merchant.security.MerchantContext;
import com.project.payment_gateway.merchant.service.WebhookConfigService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("v1/merchants/webhooks")
@RequiredArgsConstructor
public class WebhookConfigController {

    private final WebhookConfigService webhookConfigService;
    private final MerchantContext merchantContext;

    @PostMapping
    public ResponseEntity<WebhookConfigResponse> create(@Valid @RequestBody UpdateWebhookConfigRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(webhookConfigService.create(merchantContext.getMerchantId(), request));
    }

    @GetMapping
    public ResponseEntity<List<WebhookConfigResponse>> list() {
        return ResponseEntity.ok(webhookConfigService.listByMerchant(merchantContext.getMerchantId()));
    }

    @PutMapping("/{webhookConfigId}")
    public ResponseEntity<WebhookConfigResponse> update(@PathVariable UUID webhookConfigId,
                                                       @Valid @RequestBody UpdateWebhookConfigRequest request) {
        return ResponseEntity.ok(
                webhookConfigService.update(merchantContext.getMerchantId(), webhookConfigId, request));
    }

    @DeleteMapping("/{webhookConfigId}")
    public ResponseEntity<Void> delete(@PathVariable UUID webhookConfigId) {
        webhookConfigService.delete(merchantContext.getMerchantId(), webhookConfigId);
        return ResponseEntity.noContent().build();
    }
}
