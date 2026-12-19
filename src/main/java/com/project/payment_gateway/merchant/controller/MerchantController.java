package com.project.payment_gateway.merchant.controller;

import com.project.payment_gateway.merchant.dto.request.UpdateMerchantProfileRequest;
import com.project.payment_gateway.merchant.dto.response.MerchantResponse;
import com.project.payment_gateway.merchant.security.MerchantContext;
import com.project.payment_gateway.merchant.service.MerchantService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("v1/merchant")
@RequiredArgsConstructor
public class MerchantController {

    private final MerchantService merchantService;
    private final MerchantContext merchantContext;

    @GetMapping("/profile")
    public ResponseEntity<MerchantResponse> profile() {
        return ResponseEntity.ok(merchantService.getProfile(merchantContext.getMerchantId()));
    }

    @PutMapping("/profile")
    public ResponseEntity<MerchantResponse> updateProfile(@Valid @RequestBody UpdateMerchantProfileRequest request) {
        return ResponseEntity.ok(merchantService.updateProfile(merchantContext.getMerchantId(), request));
    }

    @PostMapping("/kyc/submit")
    public ResponseEntity<MerchantResponse> submitKyc() {
        return ResponseEntity.ok(merchantService.submitKyc(merchantContext.getMerchantId()));
    }
}
