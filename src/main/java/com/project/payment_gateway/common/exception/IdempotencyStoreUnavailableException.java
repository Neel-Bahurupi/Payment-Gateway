package com.project.payment_gateway.common.exception;

public class IdempotencyStoreUnavailableException extends RuntimeException {
    public IdempotencyStoreUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
