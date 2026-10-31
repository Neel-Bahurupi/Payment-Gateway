package com.project.payment_gateway.payment.gateway.adaptar;

import com.project.payment_gateway.common.enums.PaymentMethod;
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
public class NetBankingAdapter implements PaymentAdapter {

    private final PaymentProcessorRouter paymentProcessorRouter;

    @Override
    public PaymentResult initiate(PaymentRequest request) {
        log.info("Initiating net banking payment for payment id: {}", request.paymentId());

        try {
            PaymentProcessorRequest paymentProcessorRequest = PaymentProcessorRequest.nonCard(
                    request.paymentId(),
                    PaymentMethod.NETBANKING,
                    request.amount(),
                    request.methodDetails()
            );

            PaymentProcessorResponse paymentProcessorResponse =
                    paymentProcessorRouter.charge(paymentProcessorRequest);

            return switch (paymentProcessorResponse) {
                case PaymentProcessorResponse.Failure failure ->
                        new PaymentResult.Failure(failure.errorCode(), failure.errorDescription());

                case PaymentProcessorResponse.Pending pending ->
                        new PaymentResult.Pending(pending.processorReference());

                case PaymentProcessorResponse.Success success -> new PaymentResult.Success(success.bankReference());
            };
        } catch (Exception e) {
            log.error("Error while initiating net banking payment for payment id: {}. Error: {}", request.paymentId(), e.getMessage());
            return new PaymentResult.Failure("NETBANKING_INITIATION_ERROR", "Failed to initiate net banking payment.");
        }

    }

    @Override
    public PaymentResult capture(UUID paymentId) {
        return new PaymentResult.Success("NBK_REF");
    }

}
