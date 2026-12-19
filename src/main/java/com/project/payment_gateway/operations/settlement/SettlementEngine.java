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

    @Scheduled(cron = "0 0 23 * * *")
    public void runScheduled() {
        log.info("Nightly settlement running");
        run();
    }

    public void run() {
        List<UUID> merchantIds = merchantLookupService.listActiveMerchantIds();

        try (ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor()) {

            List<Future<?>> futures = new ArrayList<>();

            for (UUID merchantId : merchantIds) {
                futures.add(executorService.submit(() -> {
                    log.info("Running settlement for merchantId: {}", merchantId);
                    settlementTransactionExecutor.processForMerchant(merchantId, LocalDate.now());
                }));
            }

            for (Future<?> future : futures) {
                try {
                    future.get(); // Wait for all tasks to complete
                } catch (InterruptedException | ExecutionException ex) {
                    log.error("Error occurred while running settlement for a merchant", ex);
                    throw new RuntimeException(ex);
                }
            }

        } catch (Exception e) {
            log.error("Error occurred while running settlement", e);
        }
    }

}
