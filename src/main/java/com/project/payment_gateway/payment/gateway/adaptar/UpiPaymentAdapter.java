package com.project.payment_gateway.payment.gateway.adaptar;

import com.project.payment_gateway.payment.gateway.PaymentAdapter;
import com.project.payment_gateway.payment.gateway.dto.request.PaymentRequest;
import com.project.payment_gateway.payment.gateway.dto.response.PaymentResult;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class UpiPaymentAdapter implements PaymentAdapter {
    @Override
    public PaymentResult initiate(PaymentRequest request) {
        return null;
    }

    @Override
    public PaymentResult capture(UUID paymentId) {
        return new PaymentResult.Success("UPI_REF");
    }
}
