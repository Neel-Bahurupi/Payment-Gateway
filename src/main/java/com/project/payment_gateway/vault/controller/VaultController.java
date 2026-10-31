package com.project.payment_gateway.vault.controller;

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

import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/v1/vault")
public class VaultController {

    private final VaultService vaultService;
    UUID merchantId = UUID.fromString("550e8400-e29b-41d4-a716-446655440000"); // Replace with actual merchant ID

    @PostMapping("/tokenize")
    public ResponseEntity<TokenizeResponse> tokenise(@Valid @RequestBody TokenizeRequest request) {
        // Implement tokenization logic here
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(vaultService.tokenize(request, merchantId));
    }
}
