package com.project.payment_gateway.operations.controller;

import com.project.payment_gateway.merchant.security.MerchantContext;
import com.project.payment_gateway.operations.dto.DlqEventResponse;
import com.project.payment_gateway.operations.webhook.DlqReplayService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Lives under /v1/merchant so it sits behind the JWT chain: a merchant sees and replays
 * only their own dead webhook deliveries.
 */
@RestController
@RequestMapping("v1/merchant/dlq")
@RequiredArgsConstructor
public class DlqController {

    private final DlqReplayService dlqReplayService;
    private final MerchantContext merchantContext;

    @GetMapping
    public ResponseEntity<List<DlqEventResponse>> list() {
        return ResponseEntity.ok(dlqReplayService.listForMerchant(merchantContext.getMerchantId()));
    }

    @PostMapping("/{dlqEventId}/replay")
    public ResponseEntity<DlqEventResponse> replay(@PathVariable UUID dlqEventId) {
        return ResponseEntity.ok(dlqReplayService.replay(merchantContext.getMerchantId(), dlqEventId));
    }
}
