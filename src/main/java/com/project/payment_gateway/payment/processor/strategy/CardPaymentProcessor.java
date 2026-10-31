package com.project.payment_gateway.payment.processor.strategy;

import com.project.payment_gateway.common.util.RandomizerUtil;
import com.project.payment_gateway.payment.processor.PaymentProcessor;
import com.project.payment_gateway.payment.processor.dto.PaymentProcessorRequest;
import com.project.payment_gateway.payment.processor.dto.PaymentProcessorResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class CardPaymentProcessor implements PaymentProcessor {

    public static final String PAN_CARD_DECLINED = "40000000000000002";
    public static final String PAN_CARD_EXPIRED = "4000000000000069";

    @Override
    public PaymentProcessorResponse charge(PaymentProcessorRequest request) {

        String pan = request.pan();

        if (PAN_CARD_DECLINED.equals(pan)) {
            return new PaymentProcessorResponse.Failure("card_declined", "The card was declined.");
        } else if (PAN_CARD_EXPIRED.equals(pan)) {
            return new PaymentProcessorResponse.Failure("card_expired", "The card has expired.");
        }

        String processorReference = "CARD_PROCESSOR_" + RandomizerUtil.randomBase64(8);

        return new PaymentProcessorResponse.Pending(processorReference);
    }
}
