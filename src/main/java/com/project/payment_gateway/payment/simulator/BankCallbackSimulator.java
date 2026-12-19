package com.project.payment_gateway.payment.simulator;

import com.project.payment_gateway.common.enums.ChaosMethod;
import com.project.payment_gateway.common.enums.PaymentStatus;
import com.project.payment_gateway.common.util.RandomizerUtil;
import com.project.payment_gateway.payment.entity.Payment;
import com.project.payment_gateway.payment.repository.PaymentRepository;
import com.project.payment_gateway.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
public class BankCallbackSimulator {

    private final PaymentRepository paymentRepository;
    private final PaymentService paymentService;
    private final SimulatorConfig simulatorConfig;

    @Scheduled(fixedDelayString = "${payment.simulator.poll-interval-ms:2000}")
    public void processCallbacks() {

        LocalDateTime globalWindow = LocalDateTime.now().minusSeconds(1);

        List<Payment> payments = paymentRepository.findAllByStatusAndCreatedAtBefore(PaymentStatus.AUTHORIZING, globalWindow);

        if (payments.isEmpty()) return;

        for (Payment payment : payments) {
            simulateCallback(payment);
        }
    }

    public void simulateCallback(Payment payment) {
        SimulatorConfig.MethodSimulationConfig methodSimulationConfig =
                simulatorConfig.configFor(payment.getMethod());

        LocalDateTime dueAt = dueAt(payment, methodSimulationConfig);

        if (LocalDateTime.now().isBefore(dueAt)) {
            log.info("Payment {} is not due for callback yet. Due at: {}", payment.getId(), dueAt);
            return;
        }

        ChaosMethod chaosMethod = simulatorConfig.getChaosMode();

        switch (chaosMethod) {
            case SUCCESS -> resolve(payment, true);
            case FAILURE -> resolve(payment, false);
            case TIMEOUT -> log.info("Simulating timeout for payment {}", payment.getId());
            case NORMAL, SLOW -> resolve(payment, Math.random() * 100 < methodSimulationConfig.getSuccessRate());
        }
    }

    public void resolve(Payment payment, boolean approve) {
        if (approve) {
            String bankRef = "SIM_BANK_REF" + RandomizerUtil.randomBase64(8);
            paymentService.resolveAuthorization(payment.getId(), true, bankRef, null, null);
        } else {
            paymentService.resolveAuthorization(payment.getId(), false, null, "SIM_BANK_ERROR_CODE", "Simulated bank error");
        }
    }

    public LocalDateTime dueAt(Payment payment, SimulatorConfig.MethodSimulationConfig methodSimulationConfig) {
        int range = methodSimulationConfig.getMaxDelaySeconds() - methodSimulationConfig.getMinDelaySeconds();
        int delaySeconds = methodSimulationConfig.getMinDelaySeconds() + (int) (Math.random() * range);

        if (simulatorConfig.getChaosMode() == ChaosMethod.SLOW) {
            delaySeconds *= 2; // SLOW mode doubles the bank's response time
        }

        return payment.getCreatedAt().plusSeconds(delaySeconds);
    }


}
