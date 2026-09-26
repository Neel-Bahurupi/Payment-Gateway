package com.project.payment_gateway.payment.service;

import com.project.payment_gateway.payment.dto.request.OrderRequest;
import com.project.payment_gateway.payment.dto.response.OrderResponse;
import com.project.payment_gateway.payment.dto.response.PaymentResponse;

import java.util.List;
import java.util.UUID;

public interface OrderService {
    OrderResponse create(UUID merchantId, OrderRequest request);

    OrderResponse getById(UUID merchantId, UUID orderId);

    OrderResponse cancel(UUID merchantId, UUID orderId);

    List<PaymentResponse> listPayments(UUID merchantId, UUID orderId);
}
