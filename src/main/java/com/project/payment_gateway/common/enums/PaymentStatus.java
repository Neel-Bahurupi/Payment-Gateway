package com.project.payment_gateway.common.enums;

public enum PaymentStatus {
    CREATED,
    AUTHORIZED,
    AUTHORIZING,
    CAPTURED,
    CAPTURING,
    REFUNDED,
    PARTIALLY_REFUNDED,
    SETTLED,
    AUTH_EXPIRED,
    FAILED,
    CANCELLED
}
