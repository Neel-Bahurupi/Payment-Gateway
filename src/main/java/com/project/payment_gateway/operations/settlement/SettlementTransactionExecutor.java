package com.project.payment_gateway.operations.settlement;

import com.project.payment_gateway.common.dto.SettlementBankDetails;
import com.project.payment_gateway.common.entity.Money;
import com.project.payment_gateway.common.enums.EventAggregateType;
import com.project.payment_gateway.common.enums.SettlementStatus;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class SettlementTransactionExecutor {

    private static final double FEE_RATE = 0.02; // Assuming a 2% fee
    private static final double GST = 0.18; // Assuming an 18% GST on the fee

    private final PaymentLookupService paymentLookupService;
    private final SettlementRepository settlementRepository;
    private final SettlementPaymentRepository settlementPaymentRepository;
    private final MerchantLookupService merchantLookupService;
    private final BankTransferProcessor bankTransferProcessor;
    private final OutboxEventPublisher outboxEventPublisher;

    public void processForMerchant(UUID merchantId, LocalDate settlementDate) {
        log.info("Processing settlement for merchantId: {}, settlementDate: {}", merchantId, settlementDate);


        List<Payment> unsettledPayments = paymentLookupService
                .findUnsettledCapturedPayments(merchantId);

        if (unsettledPayments.isEmpty()) return;

        Money gross = unsettledPayments.stream()
                .map(Payment::getAmount)
                .reduce(Money::add)
                .orElseThrow();

        int fee = Math.toIntExact(Math.round(gross.getAmountUnits() * FEE_RATE));
        int gst = Math.toIntExact(Math.round(fee * GST));
        Money feeAmount = Money.of(fee, gross.getCurrency());
        Money gstAmount = Money.of(gst, gross.getCurrency());
        Money netAmount = gross.subtract(feeAmount).subtract(gstAmount);

        Settlement settlement = Settlement.builder()
                .merchantId(merchantId)
                .grossAmount(gross)
                .feeAmount(feeAmount)
                .gstAmount(gstAmount)
                .netAmount(netAmount)
                .status(SettlementStatus.INITIATED)
                .build();

        settlementRepository.save(settlement);

        try {
            List<SettlementPayment> links = unsettledPayments.stream()
                    .map(payment -> SettlementPayment.builder()
                            .id(new SettlementPaymentId(settlement.getId(), payment.getId()))
                            .settlement(settlement)
                            .build())
                    .toList();

            settlementPaymentRepository.saveAll(links);

            SettlementBankDetails settlementBankDetails = merchantLookupService.getSettlementBankDetails(merchantId);
            BankerTransferResult bankerTransferResult = bankTransferProcessor.initiate(settlement.getId(), merchantId, netAmount,
                    settlementBankDetails.accountNumber(), settlementBankDetails.ifsc());

            settlement.setStatus(SettlementStatus.TRANSER_PENDING);
            settlement.setBankReference(bankerTransferResult.registrationRef());
        } catch (Exception ex) {
            log.error("Error occurred while processing settlement for merchantId: {}, settlementDate: {}", merchantId, settlementDate, ex);
            settlement.setStatus(SettlementStatus.FAILED);
            throw new RuntimeException(ex);
        } finally {
            settlementRepository.save(settlement);
        }
    }

    @Transactional
    private void resolveTransfer(UUID settlementId, String utrNumber, String errorCode, String errorDescription) {

        Settlement settlement = settlementRepository.findById(settlementId)
                .orElseThrow(() -> new RuntimeException("Settlement not found with id: " + settlementId));

        if (utrNumber != null && !utrNumber.isEmpty()) {
            settlement.setStatus(SettlementStatus.PROCESSED);
            settlement.setBankReference(utrNumber);
            outboxEventPublisher.publish(EventAggregateType.SETTLEMENT, settlementId,
                    "SETTLEMENT_PROCESSED",
                    Map.of("settlementId", settlementId.toString(),
                            "utrNumber", utrNumber,
                            "merchantId", settlement.getMerchantId(),
                            "status", settlement.getStatus(),
                            "settlementAmount", settlement.getNetAmount().getAmountUnits(),
                            "settlementCurrency", settlement.getNetAmount().getCurrency()));
        } else {
            settlement.setStatus(SettlementStatus.FAILED);
            settlement.setBankReference(errorCode + ": " + errorDescription);
            outboxEventPublisher.publish(EventAggregateType.SETTLEMENT, settlementId,
                    "SETTLEMENT_FAILED",
                    Map.of("settlementId", settlementId.toString(),
                            "utrNumber", utrNumber,
                            "merchantId", settlement.getMerchantId(),
                            "status", settlement.getStatus(),
                            "settlementAmount", settlement.getNetAmount().getAmountUnits(),
                            "settlementCurrency", settlement.getNetAmount().getCurrency()));
        }
        settlementRepository.save(settlement);
    }

}
