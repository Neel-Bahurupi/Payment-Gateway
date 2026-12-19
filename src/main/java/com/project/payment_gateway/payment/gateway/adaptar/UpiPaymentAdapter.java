package com.project.payment_gateway.payment.gateway.adaptar;

import com.project.payment_gateway.common.enums.PaymentMethod;
import com.project.payment_gateway.common.util.RandomizerUtil;
import com.project.payment_gateway.payment.gateway.PaymentAdapter;
import com.project.payment_gateway.payment.gateway.dto.request.PaymentRequest;
import com.project.payment_gateway.payment.gateway.dto.response.PaymentResult;
import com.project.payment_gateway.payment.processor.PaymentProcessorRouter;
import com.project.payment_gateway.payment.processor.dto.PaymentProcessorRequest;
import com.project.payment_gateway.payment.processor.dto.PaymentProcessorResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class UpiPaymentAdapter implements PaymentAdapter {

    private final PaymentProcessorRouter paymentProcessorRouter;

    @Override
    public PaymentResult initiate(PaymentRequest request) {
        log.info("Initiating UPI payment for payment id: {}", request.paymentId());

        try {
            PaymentProcessorRequest processorRequest = PaymentProcessorRequest.nonCard(
                    request.paymentId(),
                    PaymentMethod.UPI,
                    request.amount(),
                    request.methodDetails()
            );

            PaymentProcessorResponse response = paymentProcessorRouter.charge(processorRequest);

            return switch (response) {
                case PaymentProcessorResponse.Failure failure ->
                        new PaymentResult.Failure(failure.errorCode(), failure.errorDescription());
                case PaymentProcessorResponse.Pending pending ->
                        new PaymentResult.Pending(pending.processorReference());
                case PaymentProcessorResponse.Success success -> new PaymentResult.Success(success.bankReference());
            };
        } catch (Exception e) {
            log.error("Error while initiating UPI payment for payment id: {}. Error: {}", request.paymentId(), e.getMessage());
            return new PaymentResult.Failure("UPI_INITIATION_ERROR", "Failed to initiate UPI payment.");
        }
    }

    @Override
    public PaymentResult capture(UUID paymentId) {
        return new PaymentResult.Success("UPI_REF_" + RandomizerUtil.randomBase64(8));
    }
}
