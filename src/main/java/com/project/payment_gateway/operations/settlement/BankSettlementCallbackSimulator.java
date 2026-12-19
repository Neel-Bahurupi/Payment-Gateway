package com.project.payment_gateway.operations.settlement;

import com.project.payment_gateway.common.enums.SettlementStatus;
import com.project.payment_gateway.common.util.RandomizerUtil;
import com.project.payment_gateway.operations.entity.Settlement;
import com.project.payment_gateway.operations.repository.SettlementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Plays the bank answering a payout request. Goes through resolveTransfer so the same path
 * (status, UTR, processedAt, outbox event) runs here as it would for a real callback.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class BankSettlementCallbackSimulator {

    private final SettlementRepository settlementRepository;
    private final SettlementTransactionExecutor settlementTransactionExecutor;

    @Scheduled(fixedDelay = 5000)
    public void processBankSettlementCallback() {
        List<Settlement> pending = settlementRepository.findByStatus(SettlementStatus.TRANSFER_PENDING);
        if (pending.isEmpty()) return;

        for (Settlement settlement : pending) {
            String utr = "UTR" + RandomizerUtil.randomBase64(12);
            log.info("Simulating bank transfer confirmation for settlementId: {}, utr: {}", settlement.getId(), utr);
            settlementTransactionExecutor.resolveTransfer(settlement.getId(), utr, null, null);
        }
    }
}
