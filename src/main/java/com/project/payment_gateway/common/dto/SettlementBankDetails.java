package com.project.payment_gateway.common.dto;

public record SettlementBankDetails(String accountNumber, String ifsc, String accountHolder) {
}
