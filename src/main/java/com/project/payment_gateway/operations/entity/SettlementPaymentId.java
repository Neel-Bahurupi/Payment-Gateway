package com.project.payment_gateway.operations.entity;

import jakarta.persistence.Embeddable;
import lombok.Data;

import java.util.UUID;

@Embeddable
@Data
public class SettlementPaymentId {

    private UUID settlementId;
    private UUID paymentId;
}
