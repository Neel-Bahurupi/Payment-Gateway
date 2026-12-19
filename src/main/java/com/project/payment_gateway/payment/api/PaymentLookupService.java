package com.project.payment_gateway.payment.api;

import com.project.payment_gateway.payment.entity.Payment;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface PaymentLookupService {

    List<Payment> findUnsettledCapturedPayments(UUID merchantId);

    void markSettled(List<Payment> payments, LocalDateTime settledAt);
}
