package com.project.payment_gateway.operations.settlement;

import com.project.payment_gateway.common.dto.SettlementBankDetails;
import com.project.payment_gateway.common.entity.Money;
import com.project.payment_gateway.common.enums.EventAggregateType;
import com.project.payment_gateway.common.enums.SettlementStatus;
import com.project.payment_gateway.common.exception.ResourceNotFoundException;
import com.project.payment_gateway.merchant.api.MerchantLookupService;
import com.project.payment_gateway.operations.entity.Settlement;
import com.project.payment_gateway.operations.entity.SettlementPayment;
import com.project.payment_gateway.operations.entity.SettlementPaymentId;
import com.project.payment_gateway.operations.repository.SettlementPaymentRepository;
import com.project.payment_gateway.operations.repository.SettlementRepository;
import com.project.payment_gateway.operations.settlement.dto.BankerTransferResult;
import com.project.payment_gateway.payment.api.PaymentLookupService;
import com.project.payment_gateway.payment.entity.Payment;
import com.project.payment_gateway.payment.outbox.OutboxEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class SettlementTransactionExecutor {

    private static final double FEE_RATE = 0.02; // 2% fee on gross
    private static final double GST_RATE = 0.18; // 18% GST on the fee

    private final PaymentLookupService paymentLookupService;
    private final SettlementRepository settlementRepository;
    private final SettlementPaymentRepository settlementPaymentRepository;
    private final MerchantLookupService merchantLookupService;
    private final BankTransferProcessor bankTransferProcessor;
    private final OutboxEventPublisher outboxEventPublisher;

    @Transactional
    public void processForMerchant(UUID merchantId, LocalDate settlementDate) {
        List<Payment> unsettledPayments = paymentLookupService.findUnsettledCapturedPayments(merchantId);

        if (unsettledPayments.isEmpty()) return;

        Money gross = unsettledPayments.stream()
                .map(Payment::getAmount)
                .reduce(Money::add)
                .orElseThrow();
        String currency = gross.getCurrency();

        int fee = Math.toIntExact(Math.round(gross.getAmountUnits() * FEE_RATE));
        int gst = Math.toIntExact(Math.round(fee * GST_RATE));
        Money feeAmount = Money.of(fee, currency);
        Money gstAmount = Money.of(gst, currency);
        Money netAmount = gross.subtract(feeAmount).subtract(gstAmount);

        Settlement settlement = settlementRepository.save(Settlement.builder()
                .merchantId(merchantId)
                .grossAmount(gross)
                .feeAmount(feeAmount)
                .gstAmount(gstAmount)
                .refundAmount(Money.of(0, currency))
                .netAmount(netAmount)
                .status(SettlementStatus.INITIATED)
                .build());

        List<SettlementPayment> links = unsettledPayments.stream()
                .map(payment -> SettlementPayment.builder()
                        .id(new SettlementPaymentId(settlement.getId(), payment.getId()))
                        .settlement(settlement)
                        .build())
                .toList();
        settlementPaymentRepository.saveAll(links);

        SettlementBankDetails bankDetails = merchantLookupService.getSettlementBankDetails(merchantId);

        try {
            BankerTransferResult transfer = bankTransferProcessor.initiate(
                    settlement.getId(), merchantId, netAmount,
                    bankDetails.accountNumber(), bankDetails.ifsc());

            settlement.setStatus(SettlementStatus.TRANSFER_PENDING);
            settlement.setBankReference(transfer.registrationRef());
        } catch (Exception ex) {
            log.error("Bank transfer initiation failed for settlementId: {}, merchantId: {}", settlement.getId(), merchantId, ex);
            settlement.setStatus(SettlementStatus.FAILED);
            settlement.setFailureReason(ex.getMessage());
            return;
        }

        paymentLookupService.markSettled(unsettledPayments, LocalDateTime.now());

        log.info("Settlement {} initiated for merchantId: {}, {} payments, net {} {}",
                settlement.getId(), merchantId, unsettledPayments.size(), netAmount.getAmountUnits(), currency);
    }

    @Transactional
    public void resolveTransfer(UUID settlementId, String utrNumber, String errorCode, String errorDescription) {
        Settlement settlement = settlementRepository.findById(settlementId)
                .orElseThrow(() -> new ResourceNotFoundException("Settlement", settlementId));

        if (settlement.getStatus() != SettlementStatus.TRANSFER_PENDING) {
            log.warn("Ignoring transfer callback for settlementId: {} in status {}", settlementId, settlement.getStatus());
            return;
        }

        if (utrNumber != null && !utrNumber.isBlank()) {
            settlement.setStatus(SettlementStatus.PROCESSED);
            settlement.setBankReference(utrNumber);
            settlement.setProcessedAt(LocalDateTime.now());

            outboxEventPublisher.publish(EventAggregateType.SETTLEMENT, settlementId, "SETTLEMENT_PROCESSED",
                    Map.of("settlementId", settlementId.toString(),
                            "merchantId", settlement.getMerchantId().toString(),
                            "status", settlement.getStatus().name(),
                            "utrNumber", utrNumber,
                            "settlementAmount", settlement.getNetAmount().getAmountUnits(),
                            "settlementCurrency", settlement.getNetAmount().getCurrency()));
        } else {
            settlement.setStatus(SettlementStatus.FAILED);
            settlement.setFailureReason(errorCode + ": " + errorDescription);

            outboxEventPublisher.publish(EventAggregateType.SETTLEMENT, settlementId, "SETTLEMENT_FAILED",
                    Map.of("settlementId", settlementId.toString(),
                            "merchantId", settlement.getMerchantId().toString(),
                            "status", settlement.getStatus().name(),
                            "errorCode", String.valueOf(errorCode),
                            "errorDescription", String.valueOf(errorDescription),
                            "settlementAmount", settlement.getNetAmount().getAmountUnits(),
                            "settlementCurrency", settlement.getNetAmount().getCurrency()));
        }

        settlementRepository.save(settlement);
    }
}
