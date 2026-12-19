package com.project.payment_gateway.merchant.service.impl;

import com.project.payment_gateway.common.exception.ResourceNotFoundException;
import com.project.payment_gateway.common.util.RandomizerUtil;
import com.project.payment_gateway.merchant.dto.request.UpdateWebhookConfigRequest;
import com.project.payment_gateway.merchant.dto.response.WebhookConfigResponse;
import com.project.payment_gateway.merchant.entity.Merchant;
import com.project.payment_gateway.merchant.entity.MerchantWebhookConfig;
import com.project.payment_gateway.merchant.mapper.WebhookConfigMapper;
import com.project.payment_gateway.merchant.respository.MerchantRepository;
import com.project.payment_gateway.merchant.respository.WebhookConfigRepository;
import com.project.payment_gateway.merchant.service.WebhookConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.encrypt.BytesEncryptor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@Service
@Transactional(readOnly = true)
public class WebhookConfigServiceImpl implements WebhookConfigService {

    private final MerchantRepository merchantRepository;
    private final WebhookConfigRepository webhookConfigRepository;
    private final BytesEncryptor bytesEncryptor;
    private final WebhookConfigMapper webhookConfigMapper;

    @Override
    @Transactional
    public WebhookConfigResponse create(UUID merchantId, UpdateWebhookConfigRequest request) {
        Merchant merchant = merchantRepository.findById(merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Merchant", merchantId));

        String rawSecret = RandomizerUtil.randomBase64(32);
        String encryptedSecret = Base64.getEncoder()
                .encodeToString(bytesEncryptor.encrypt(rawSecret.getBytes(StandardCharsets.UTF_8)));

        MerchantWebhookConfig config = MerchantWebhookConfig.builder()
                .merchant(merchant)
                .targetUrl(request.targetUrl())
                .enabled(request.enabled() == null || request.enabled())
                .eventTypes(request.eventTypes())
                .webhookSecret(encryptedSecret)
                .build();

        config = webhookConfigRepository.save(config);
        return webhookConfigMapper.toResponse(config, rawSecret);
    }

    @Override
    @Transactional
    public WebhookConfigResponse update(UUID merchantId, UUID webhookConfigId, UpdateWebhookConfigRequest request) {
        MerchantWebhookConfig config = findOwned(merchantId, webhookConfigId);

        config.setTargetUrl(request.targetUrl());
        config.setEventTypes(request.eventTypes());
        if (request.enabled() != null) {
            config.setEnabled(request.enabled());
        }

        return webhookConfigMapper.toResponse(config);
    }

    @Override
    @Transactional
    public void delete(UUID merchantId, UUID webhookConfigId) {
        webhookConfigRepository.delete(findOwned(merchantId, webhookConfigId));
    }

    @Override
    public List<WebhookConfigResponse> listByMerchant(UUID merchantId) {
        return webhookConfigMapper.toResponseList(webhookConfigRepository.findByMerchant_Id(merchantId));
    }

    private MerchantWebhookConfig findOwned(UUID merchantId, UUID webhookConfigId) {
        return webhookConfigRepository.findByIdAndMerchant_Id(webhookConfigId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("webhook_config", webhookConfigId));
    }
}
