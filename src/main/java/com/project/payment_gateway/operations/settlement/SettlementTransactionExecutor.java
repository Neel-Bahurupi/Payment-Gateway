package com.project.payment_gateway.operations.settlement;

import com.project.payment_gateway.common.dto.SettlementBankDetails;
import com.project.payment_gateway.common.entity.Money;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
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

}
