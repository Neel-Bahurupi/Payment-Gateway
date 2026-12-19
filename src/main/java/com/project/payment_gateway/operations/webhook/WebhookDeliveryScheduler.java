package com.project.payment_gateway.operations.webhook;

import com.project.payment_gateway.common.enums.WebhookEventStatus;
import com.project.payment_gateway.operations.entity.WebhookEvent;
import com.project.payment_gateway.operations.repository.WebhookEventRepository;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@RequiredArgsConstructor
@Component
public class WebhookDeliveryScheduler {

    private final WebhookRetryQueue retryQueue;
    private final WebhookEventRepository webhookEventRepository;
    private final WebhookDeliveryExecutor webhookDeliveryExecutor;
    private final int batchSize = 100;
    private ExecutorService virtualThreadExecutor;

    @PostConstruct
    void init() {
        virtualThreadExecutor = Executors.newVirtualThreadPerTaskExecutor();
    }

    @PreDestroy
    void shutDown() {
        virtualThreadExecutor.shutdown();
    }

    @Scheduled(fixedDelay = 1000)
    public void pollAndDeliver() {
        Set<UUID> due = retryQueue.pollDue(batchSize);
        if (due.isEmpty()) {
            return;
        }

        for (UUID webhookEventId : due) {
            virtualThreadExecutor.submit(() -> {
                webhookDeliveryExecutor.deliver(webhookEventId);
            });
        }
    }

    @Scheduled(fixedDelay = 10000)
    public void reconcileFormDatabase() {
        LocalDateTime now = LocalDateTime.now();
        List<WebhookEvent> dueEvents = webhookEventRepository
                .findByStatusAndNextRetryAtBefore(WebhookEventStatus.PENDING, now);

        for (WebhookEvent event : dueEvents) {
            retryQueue.enqueueIfAbsent(event.getId().toString(), event.getNextRetryAt());
        }
    }

}
