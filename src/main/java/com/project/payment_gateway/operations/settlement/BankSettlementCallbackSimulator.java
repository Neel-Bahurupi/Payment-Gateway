package com.project.payment_gateway.operations.settlement;

import com.project.payment_gateway.common.enums.SettlementStatus;
import com.project.payment_gateway.operations.entity.Settlement;
import com.project.payment_gateway.operations.repository.SettlementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
public class BankSettlementCallbackSimulator {

    private final SettlementRepository settlementRepository;

    @Scheduled(fixedDelay = 5000)
    public void processBankSettlementCallback() {
        log.info("Simulating bank settlement callback");
        List<Settlement> settlements = settlementRepository.findByStatus(SettlementStatus.TRANSER_PENDING);

        if (settlements.isEmpty()) return;

        for (Settlement settlement : settlements) {
            log.info("Processing bank settlement callback for settlementId: {}", settlement.getId());
            settlement.setStatus(SettlementStatus.PROCESSED);
            settlementRepository.save(settlement);
        }

    }

    private void simulateCallback(Settlement settlement) {
        log.info("Simulating bank settlement callback for settlementId: {}", settlement.getId());
    }
}
