package com.project.payment_gateway.vault.service.impl;

import com.project.payment_gateway.common.entity.Money;
import com.project.payment_gateway.common.enums.CardBrand;
import com.project.payment_gateway.common.exception.ResourceNotFoundException;
import com.project.payment_gateway.common.util.RandomizerUtil;
import com.project.payment_gateway.payment.processor.PaymentProcessorRouter;
import com.project.payment_gateway.payment.processor.dto.PaymentProcessorRequest;
import com.project.payment_gateway.payment.processor.dto.PaymentProcessorResponse;
import com.project.payment_gateway.vault.config.VaultEncryptionConfig;
import com.project.payment_gateway.vault.dto.request.TokenizeRequest;
import com.project.payment_gateway.vault.dto.response.TokenizeResponse;
import com.project.payment_gateway.vault.entity.CardToken;
import com.project.payment_gateway.vault.entity.VaultCard;
import com.project.payment_gateway.vault.repository.CardTokenRepository;
import com.project.payment_gateway.vault.repository.VaultCardRepository;
import com.project.payment_gateway.vault.service.VaultService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.encrypt.BytesEncryptor;
import org.springframework.security.crypto.keygen.KeyGenerators;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;


@Service
@RequiredArgsConstructor
@Slf4j
public class VaultServiceImpl implements VaultService {

    private final VaultCardRepository vaultCardRepository;
    private final CardTokenRepository cardTokenRepository;
    private final BytesEncryptor dekEncrypter;
    private final PaymentProcessorRouter paymentProcessorRouter;

    @Override
    @Transactional
    public TokenizeResponse tokenize(TokenizeRequest request, UUID merchantId) {

        String lastFour = request.pan().substring(request.pan().length() - 4);
        String bin = request.pan().substring(0, 6);
        CardBrand cardBrand = detectCardBrand(request.pan());

        byte[] dek = KeyGenerators.secureRandom(32).generateKey();
        byte[] encryptedPan = VaultEncryptionConfig.panEncryptor(dek).
                encrypt(request.pan().getBytes(StandardCharsets.UTF_8));
        byte[] encryptedDek = dekEncrypter.encrypt(dek);

        VaultCard vaultCard = VaultCard.builder()
                .bin(bin)
                .lastFour(lastFour)
                .brand(cardBrand)
                .encryptedPan(encryptedPan)
                .encryptedDek(encryptedDek)
                .expiryMonth(String.format("%02d", request.expiryMonth()))
                .expiryYear(request.expiryYear().toString())
                .cardHolderName(request.cardHolderName())
                .build();

        vaultCardRepository.save(vaultCard);

        String token = "tok_" + RandomizerUtil.randomBase64(32);

        cardTokenRepository.save(CardToken.builder()
                .vaultCard(vaultCard)
                .token(token)
                .customer(request.customerId())
                .merchant(merchantId)
                .build());

        return new TokenizeResponse(token, lastFour, cardBrand, request.expiryMonth(), request.expiryYear());
    }

    @Override
    @Transactional
    public PaymentProcessorResponse charge(UUID paymentId, String token, Money amount, Map<String, Object> methodDetails) {
        CardToken cardToken = cardTokenRepository.findByTokenAndRevokedAtIsNull(token)
                .orElseThrow(() -> new ResourceNotFoundException("CardToken", token));

        VaultCard vaultCard = cardToken.getVaultCard();

        try {
            byte[] dek = dekEncrypter.decrypt(vaultCard.getEncryptedDek());
            byte[] panByte = VaultEncryptionConfig.panEncryptor(dek).decrypt(vaultCard.getEncryptedPan());

            String pan = new String(panByte, StandardCharsets.UTF_8);
            String expiry = vaultCard.getExpiryMonth() + "/" + vaultCard.getExpiryYear();

            PaymentProcessorRequest paymentProcessorRequest = PaymentProcessorRequest.
                    card(paymentId, pan, expiry, amount, methodDetails);

            PaymentProcessorResponse response = paymentProcessorRouter.charge(paymentProcessorRequest);

            log.info("Vault charge registered, token={}*****", token.substring(0, 4));

            return response;
        } catch (Exception e) {
            log.error("Error occurred while charging the vault card", e);
            return new PaymentProcessorResponse.Failure("VAULT_CHARGE", e.getMessage());
        }
    }

    private CardBrand detectCardBrand(String pan) {
        if (pan.startsWith("4")) return CardBrand.VISA;
        else if (pan.startsWith("5") || pan.startsWith("2")) return CardBrand.MASTERCARD;
        else if (pan.startsWith("37") || pan.startsWith("34")) return CardBrand.AMEX;
        else return CardBrand.RUPAY;
    }
}
