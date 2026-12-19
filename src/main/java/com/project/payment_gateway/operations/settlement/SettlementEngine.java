package com.project.payment_gateway.operations.settlement;

import com.project.payment_gateway.merchant.api.MerchantLookupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

@Slf4j
@Component
@RequiredArgsConstructor
public class SettlementEngine {

    private final MerchantLookupService merchantLookupService;
    private final SettlementTransactionExecutor settlementTransactionExecutor;

    @Scheduled(cron = "0 0 23 * * *", zone = "Asia/Kolkata")
    public void runScheduled() {
        log.info("Nightly settlement running");
        run();
    }

    public void run() {
        List<UUID> merchantIds = merchantLookupService.listActiveMerchantIds();
        LocalDate settlementDate = LocalDate.now();

        try (ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor()) {
            List<UUID> submitted = new ArrayList<>(merchantIds.size());
            List<Future<?>> futures = new ArrayList<>(merchantIds.size());

            for (UUID merchantId : merchantIds) {
                submitted.add(merchantId);
                futures.add(executorService.submit(() ->
                        settlementTransactionExecutor.processForMerchant(merchantId, settlementDate)));
            }

            int failed = 0;
            for (int i = 0; i < futures.size(); i++) {
                try {
                    futures.get(i).get();
                } catch (ExecutionException ex) {
                    failed++;
                    log.error("Settlement failed for merchantId: {}", submitted.get(i), ex.getCause());
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    log.warn("Settlement run interrupted after {} of {} merchants", i, futures.size());
                    return;
                }
            }

            log.info("Settlement run finished: {} merchants, {} failed", merchantIds.size(), failed);
        }
    }
}
