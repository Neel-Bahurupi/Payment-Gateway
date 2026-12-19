package com.project.payment_gateway.operations.entity;

import jakarta.persistence.Embeddable;
import lombok.*;

import java.util.UUID;

@Embeddable
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
@Builder
public class SettlementPaymentId {

    private UUID settlementId;
    private UUID paymentId;
}
