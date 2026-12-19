package com.project.payment_gateway.operations.entity;


import com.project.payment_gateway.common.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "dlq_event")
@Builder
@Getter
@Setter
@RequiredArgsConstructor
@AllArgsConstructor
public class DlqEvent extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    // null when the consumer failed before it could resolve a merchant
    @Column(name = "merchant_id")
    private UUID merchantId;

    @Column(length = 1000)
    private String finalError;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> payload;

    // null for consumer-side failures: no WebhookEvent was ever persisted
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "webhook_event_id")
    private WebhookEvent webhookEvent;

    private LocalDateTime movedAt;

    private LocalDateTime replayedAt;


}