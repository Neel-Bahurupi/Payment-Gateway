package com.project.payment_gateway.payment.repository;

import com.project.payment_gateway.payment.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PaymentRespository extends JpaRepository<Payment, UUID> {
    List<Payment> findByOrderId(UUID id);
}
