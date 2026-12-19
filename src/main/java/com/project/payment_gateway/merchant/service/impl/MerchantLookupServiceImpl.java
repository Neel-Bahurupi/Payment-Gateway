package com.project.payment_gateway.merchant.service.impl;

import com.project.payment_gateway.common.dto.SettlementBankDetails;
import com.project.payment_gateway.common.dto.WebhookTarget;
import com.project.payment_gateway.common.enums.MerchantStatus;
import com.project.payment_gateway.common.exception.ResourceNotFoundException;
import com.project.payment_gateway.merchant.api.MerchantLookupService;
import com.project.payment_gateway.merchant.entity.Merchant;
import com.project.payment_gateway.merchant.respository.MerchantRepository;
import com.project.payment_gateway.merchant.respository.WebhookConfigRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.encrypt.BytesEncryptor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@Service
@Slf4j
public class MerchantLookupServiceImpl implements MerchantLookupService {

    private final MerchantRepository merchantRepository;
    private final WebhookConfigRepository webhookConfigRepository;
    private final BytesEncryptor bytesEncryptor;

    @Override
    public List<WebhookTarget> getActiveConfigForEvent(UUID merchantId, String eventType) {
        return webhookConfigRepository.findByMerchant_IdAndEnabledTrue(merchantId).stream()
                .filter(config -> config.isSubscribedToEvent(eventType))
                .map(config -> {
                    byte[] decryptedSecretBytes = bytesEncryptor.decrypt(Base64.getDecoder().decode(config.getWebhookSecret()));
                    String decryptedSecret = new String(decryptedSecretBytes, StandardCharsets.UTF_8);
                    return new WebhookTarget(config.getId(),
                            config.getTargetUrl(),
                            decryptedSecret);
                })
                .toList();
    }

    @Override
    public List<UUID> listActiveMerchantIds() {
        return merchantRepository.findByStatus(MerchantStatus.ACTIVE)
                .stream()
                .map(Merchant::getId)
                .toList();
    }

    @Override
    public SettlementBankDetails getSettlementBankDetails(UUID merchantId) {
        Merchant merchant = merchantRepository.findById(merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Merchant ", merchantId));

        return new SettlementBankDetails(
                merchant.getSettlementBankAccount(),
                merchant.getSettlementBankIfsc(),
                merchant.getSettlementBankAccountHolderName()
        );
    }
}
