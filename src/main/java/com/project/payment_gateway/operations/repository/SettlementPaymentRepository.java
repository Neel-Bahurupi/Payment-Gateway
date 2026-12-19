package com.project.payment_gateway.operations.repository;

import com.project.payment_gateway.operations.entity.SettlementPayment;
import com.project.payment_gateway.operations.entity.SettlementPaymentId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SettlementPaymentRepository extends JpaRepository<SettlementPayment, SettlementPaymentId> {
}
