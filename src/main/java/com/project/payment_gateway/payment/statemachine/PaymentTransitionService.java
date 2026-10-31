package com.project.payment_gateway.payment.statemachine;

import com.project.payment_gateway.common.enums.PaymentActor;
import com.project.payment_gateway.common.enums.PaymentEvent;
import com.project.payment_gateway.common.enums.PaymentStatus;
import com.project.payment_gateway.payment.entity.Payment;
import com.project.payment_gateway.payment.entity.PaymentTransitionLog;
import com.project.payment_gateway.payment.repository.PaymentTransitionLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class PaymentTransitionService {

    private final PaymentTransitionLogRepository paymentTransitionLogRepository;
    private final PaymentStateMachine paymentStateMachine;

    public PaymentStatus apply(Payment payment, PaymentEvent event) {
        PaymentStatus from = payment.getStatus();
        PaymentStatus next = paymentStateMachine.transition(from, event);

        PaymentTransitionLog log = PaymentTransitionLog.builder()
                .payment(payment)
                .fromStatus(from)
                .toStatus(next)
                .event(event)
                .actor(PaymentActor.SYSTEM) // TODO: fetch merchant context to identify actor
                .occurredAt(LocalDateTime.now())
                .build();
        payment.setStatus(next);
        
        paymentTransitionLogRepository.save(log);

        return next;
    }
}
