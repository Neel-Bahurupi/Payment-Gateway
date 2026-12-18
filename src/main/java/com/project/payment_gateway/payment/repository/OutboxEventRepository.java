package com.project.payment_gateway.payment.repository;

import com.project.payment_gateway.common.enums.OutboxStatus;
import com.project.payment_gateway.payment.entity.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    @Query(value = """
                SELECT * FROM outbox_event
                    WHERE status = :#{#status.name()}
                    ORDER BY created_at
                    LIMIT 100
                    FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxEvent> findByStatusOrderByCreatedAtAsc(OutboxStatus status);

}
