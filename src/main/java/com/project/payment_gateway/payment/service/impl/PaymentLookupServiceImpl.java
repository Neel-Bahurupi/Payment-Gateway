package com.project.payment_gateway.payment.service.impl;

import com.project.payment_gateway.common.enums.PaymentEvent;
import com.project.payment_gateway.common.enums.PaymentStatus;
import com.project.payment_gateway.payment.api.PaymentLookupService;
import com.project.payment_gateway.payment.entity.Payment;
import com.project.payment_gateway.payment.repository.PaymentRepository;
import com.project.payment_gateway.payment.statemachine.PaymentTransitionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentLookupServiceImpl implements PaymentLookupService {

    private final PaymentRepository paymentRepository;
    private final PaymentTransitionService paymentTransitionService;

    @Override
    public List<Payment> findUnsettledCapturedPayments(UUID merchantId) {
        return paymentRepository.findWithLockByMerchantIdAndStatusAndSettledAtIsNull(merchantId, PaymentStatus.CAPTURED);
    }
    
    @Override
    @Transactional
    public void markSettled(List<Payment> payments, LocalDateTime settledAt) {
        for (Payment payment : payments) {
            paymentTransitionService.apply(payment, PaymentEvent.SETTLE);
            payment.setSettledAt(settledAt);
        }
        paymentRepository.saveAll(payments);
    }
}
