package com.project.payment_gateway.payment.gateway;

import com.project.payment_gateway.common.enums.PaymentMethod;
import com.project.payment_gateway.payment.gateway.dto.request.PaymentRequest;
import com.project.payment_gateway.payment.gateway.dto.response.PaymentResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class PaymentGatewayRouter {

    private final Map<PaymentMethod, PaymentAdapter> paymentAdapters;

    public PaymentResult initiate(PaymentRequest request) {
        PaymentAdapter adapter = paymentAdapters.get(request.method());
        if (adapter == null) {
            throw new IllegalArgumentException("Unsupported payment method: " + request.method());
        }
        return adapter.initiate(request);
    }

    public PaymentResult capture(PaymentMethod method, UUID paymentId) {
        PaymentAdapter adapter = paymentAdapters.get(method);
        if (adapter == null) {
            throw new IllegalArgumentException("Unsupported payment method: " + method);
        }
        return adapter.capture(paymentId);
    }
}
