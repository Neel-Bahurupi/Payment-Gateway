package com.project.payment_gateway.vault.controller;

import com.project.payment_gateway.merchant.security.MerchantContext;
import com.project.payment_gateway.vault.dto.request.TokenizeRequest;
import com.project.payment_gateway.vault.dto.response.TokenizeResponse;
import com.project.payment_gateway.vault.service.VaultService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/v1/vault")
public class VaultController {

    private final VaultService vaultService;
    private final MerchantContext merchantContext;

    @PostMapping("/tokenize")
    public ResponseEntity<TokenizeResponse> tokenise(@Valid @RequestBody TokenizeRequest request) {
        // Implement tokenization logic here
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(vaultService.tokenize(request, merchantContext.getMerchantId()));
    }
}
