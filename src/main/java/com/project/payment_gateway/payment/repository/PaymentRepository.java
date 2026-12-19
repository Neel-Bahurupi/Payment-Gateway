package com.project.payment_gateway.payment.repository;

import com.project.payment_gateway.common.enums.PaymentStatus;
import com.project.payment_gateway.payment.entity.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    List<Payment> findByOrderId(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Payment> findWithLockByIdAndMerchantId(UUID paymentId, UUID merchantId);

    List<Payment> findAllByStatusAndCreatedAtBefore(PaymentStatus paymentStatus, LocalDateTime globalWindow);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Payment> findWithLockById(UUID paymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Payment> findWithLockByMerchantIdAndStatusAndSettledAtIsNull(UUID merchantId, PaymentStatus paymentStatus);
}
