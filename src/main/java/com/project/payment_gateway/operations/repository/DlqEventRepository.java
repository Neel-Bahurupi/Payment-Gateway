package com.project.payment_gateway.operations.repository;

import com.project.payment_gateway.operations.entity.DlqEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DlqEventRepository extends JpaRepository<DlqEvent, UUID> {

    List<DlqEvent> findByMerchantIdOrderByMovedAtDesc(UUID merchantId);

    Optional<DlqEvent> findByIdAndMerchantId(UUID id, UUID merchantId);
}
