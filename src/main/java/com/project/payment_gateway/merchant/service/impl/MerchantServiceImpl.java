package com.project.payment_gateway.merchant.service.impl;

import com.project.payment_gateway.common.enums.MerchantStatus;
import com.project.payment_gateway.common.exception.BusinessRuleViolationException;
import com.project.payment_gateway.common.exception.ResourceNotFoundException;
import com.project.payment_gateway.merchant.dto.request.UpdateMerchantProfileRequest;
import com.project.payment_gateway.merchant.dto.response.MerchantResponse;
import com.project.payment_gateway.merchant.entity.Merchant;
import com.project.payment_gateway.merchant.mapper.MerchantMapper;
import com.project.payment_gateway.merchant.respository.MerchantRepository;
import com.project.payment_gateway.merchant.service.MerchantService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class MerchantServiceImpl implements MerchantService {

    private final MerchantRepository merchantRepository;
    private final MerchantMapper merchantMapper;

    @Override
    public MerchantResponse getProfile(UUID merchantId) {
        return merchantMapper.toResponse(find(merchantId));
    }

    @Override
    @Transactional
    public MerchantResponse updateProfile(UUID merchantId, UpdateMerchantProfileRequest request) {
        Merchant merchant = find(merchantId);

        if (request.businessName() != null) merchant.setBusinessName(request.businessName());
        if (request.businessType() != null) merchant.setBusinessType(request.businessType());
        if (request.websiteUrl() != null) merchant.setWebsiteUrl(request.websiteUrl());
        if (request.contactNumber() != null) merchant.setContactNumber(request.contactNumber());
        if (request.gstId() != null) merchant.setGstId(request.gstId());
        if (request.panId() != null) merchant.setPanId(request.panId());
        if (request.settlementBankAccount() != null) merchant.setSettlementBankAccount(request.settlementBankAccount());
        if (request.settlementBankIfsc() != null) merchant.setSettlementBankIfsc(request.settlementBankIfsc());
        if (request.settlementBankAccountHolderName() != null) merchant.setSettlementBankAccountHolderName(request.settlementBankAccountHolderName());

        return merchantMapper.toResponse(merchant);
    }

    /**
     * Simulated KYC: there is no reviewer in this system, so a merchant whose profile carries
     * everything settlement needs is approved on the spot. A real gateway would park the
     * merchant in a review queue here and have an operator move them to ACTIVE.
     */
    @Override
    @Transactional
    public MerchantResponse submitKyc(UUID merchantId) {
        Merchant merchant = find(merchantId);

        if (merchant.getStatus() == MerchantStatus.ACTIVE) {
            return merchantMapper.toResponse(merchant);
        }
        if (merchant.getStatus() == MerchantStatus.SUSPENDED) {
            throw new BusinessRuleViolationException("MERCHANT_SUSPENDED", "A suspended merchant cannot submit KYC");
        }

        List<String> missing = new ArrayList<>();
        if (isBlank(merchant.getPanId())) missing.add("panId");
        if (isBlank(merchant.getSettlementBankAccount())) missing.add("settlementBankAccount");
        if (isBlank(merchant.getSettlementBankIfsc())) missing.add("settlementBankIfsc");
        if (isBlank(merchant.getSettlementBankAccountHolderName())) missing.add("settlementBankAccountHolderName");

        if (!missing.isEmpty()) {
            throw new BusinessRuleViolationException("KYC_INCOMPLETE",
                    "Update the profile with: " + String.join(", ", missing));
        }

        merchant.setStatus(MerchantStatus.ACTIVE);
        log.info("Merchant {} activated after KYC submission", merchantId);

        return merchantMapper.toResponse(merchant);
    }

    private Merchant find(UUID merchantId) {
        return merchantRepository.findById(merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Merchant", merchantId));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
